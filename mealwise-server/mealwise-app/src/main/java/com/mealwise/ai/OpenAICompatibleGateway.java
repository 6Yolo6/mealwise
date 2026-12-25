package com.mealwise.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.config.AIGatewayConfig;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class OpenAICompatibleGateway implements AiGatewayService {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final OkHttpClient http = new OkHttpClient.Builder().retryOnConnectionFailure(false).build();
    private final AIGatewayConfig config;
    private final ObjectMapper json;

    @Override
    public AiResult<JsonNode> vision(VisionRequest request) {
        String instructions = request.userPrompt() + "\n仅返回符合以下 JSON Schema 的 JSON，不要附带解释或 Markdown：\n"
                + request.outputSchema().getSchemaNode();
        var prompt = new Prompt(request.systemPrompt(), instructions, request.imageUrl(), null, null);
        return invoke(prompt, reply -> {
            var result = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(reply.text());
            return result != null && request.outputSchema().validate(result).isEmpty() ? result : null;
        });
    }

    @Override
    public AiResult<String> chat(ChatRequest request) {
        return invoke(new Prompt(request.systemPrompt(), request.userPrompt(), null, null, null), ResponsesReply::text);
    }

    @Override
    public AiResult<ResponsesReply> respond(ResponsesRequest request) {
        return invoke(new Prompt(null, request.input(), null, request.previousResponseId(), request.tools()), reply -> reply);
    }

    private <T> AiResult<T> invoke(Prompt prompt, Decoder<T> decoder) {
        if (!StringUtils.hasText(config.apiKey()) && config.baseUrl().startsWith("https://dashscope.aliyuncs.com/")) {
            return AiResult.failure(ErrorCode.AI_UNAVAILABLE);
        }
        boolean vision = prompt.imageUrl() != null;
        boolean responses = config.provider().equals("openai-responses");
        boolean fallback = vision && StringUtils.hasText(config.visionFallback());
        String model = vision ? config.visionModel() : config.textModel();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.min(config.timeoutMs(), 15_000));
        ErrorCode error = ErrorCode.AI_UNAVAILABLE;
        for (int attempt = 0; attempt <= config.maxRetries(); attempt++) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                return AiResult.failure(ErrorCode.AI_TIMEOUT);
            }
            boolean canRetry = attempt < config.maxRetries();
            long timeout = canRetry && (responses || fallback) ? remaining * 2 / 3 : remaining;
            try {
                var request = buildRequest(prompt, model, responses);
                var call = http.newCall(request);
                call.timeout().timeout(Math.max(1, timeout), TimeUnit.NANOSECONDS);
                try (var response = call.execute()) {
                    if (response.isSuccessful() && response.body() != null) {
                        String raw = response.body().string();
                        JsonNode envelope = json.readTree(raw);
                        ResponsesReply reply = parseReply(envelope, responses);
                        T data = StringUtils.hasText(reply.text()) ? decoder.decode(reply) : null;
                        if (data != null) {
                            return new AiResult<>(data, model, raw, null);
                        }
                        error = ErrorCode.AI_PARSE_ERROR;
                    } else {
                        error = switch (response.code()) {
                            case 408, 504 -> ErrorCode.AI_TIMEOUT;
                            default -> ErrorCode.AI_UNAVAILABLE;
                        };
                    }
                }
            } catch (InterruptedIOException timeoutException) {
                error = ErrorCode.AI_TIMEOUT;
            } catch (JsonProcessingException parseException) {
                error = ErrorCode.AI_PARSE_ERROR;
            } catch (IOException transportError) {
                error = ErrorCode.AI_UNAVAILABLE;
            }
            log.warn("ai_request_failed model={} attempt={} code={}", model, attempt + 1, error);
            if (responses) {
                responses = false;
            } else if (fallback && (error != ErrorCode.AI_PARSE_ERROR || attempt + 1 == config.maxRetries())) {
                model = config.visionFallback();
                fallback = false;
            }
        }
        return AiResult.failure(error);
    }

    private Request buildRequest(Prompt prompt, String model, boolean responses) throws JsonProcessingException {
        ObjectNode body = json.createObjectNode().put("model", model);
        var messages = body.putArray(responses ? "input" : "messages");
        if (StringUtils.hasText(prompt.system())) {
            messages.addObject().put("role", "system").put("content", prompt.system());
        }
        var user = messages.addObject().put("role", "user");
        if (prompt.imageUrl() == null) {
            user.put("content", prompt.input());
        } else {
            var parts = user.putArray("content");
            parts.addObject().put("type", responses ? "input_text" : "text").put("text", prompt.input());
            if (responses) {
                parts.addObject().put("type", "input_image").put("image_url", prompt.imageUrl());
            } else {
                parts.addObject().put("type", "image_url").putObject("image_url").put("url", prompt.imageUrl());
            }
        }
        if (responses) {
            body.put("store", config.responses().store()).put("truncation", config.responses().truncation());
            if (StringUtils.hasText(prompt.previousId())) {
                body.put("previous_response_id", prompt.previousId());
            }
            if (prompt.tools() != null && !prompt.tools().isEmpty()) {
                body.set("tools", json.valueToTree(prompt.tools()));
            }
        }
        var builder = new Request.Builder().url(config.endpoint(responses))
                .post(RequestBody.create(json.writeValueAsBytes(body), JSON));
        if (StringUtils.hasText(config.apiKey())) {
            builder.header("Authorization", "Bearer " + config.apiKey());
        }
        return builder.build();
    }

    private ResponsesReply parseReply(JsonNode envelope, boolean responses) {
        String id = envelope.path("id").asText(null);
        if (!responses) {
            return new ResponsesReply(id, envelope.at("/choices/0/message/content").asText(""));
        }
        var text = new StringBuilder();
        for (var output : envelope.path("output")) {
            for (var part : output.path("content")) {
                if ("output_text".equals(part.path("type").asText())) {
                    text.append(part.path("text").asText(""));
                }
            }
        }
        return new ResponsesReply(id, text.toString());
    }

    private interface Decoder<T> {
        T decode(ResponsesReply reply) throws JsonProcessingException;
    }

    private record Prompt(String system, String input, String imageUrl, String previousId, List<JsonNode> tools) {}
}
