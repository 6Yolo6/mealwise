package com.mealwise.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.config.AIGatewayConfig;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpenAICompatibleGatewayTest {
    private static final String IMAGE = "data:image/jpeg;base64,YWJj";
    private static final String CANDIDATES = "[{\"name\":\"番茄\",\"confidence\":0.4}]";
    private static final String CHAT = "/v1/chat/completions";
    private static final String RESPONSES = "/v1/responses";
    private final ObjectMapper json = new ObjectMapper();
    private final List<Captured> requests = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedQueue<Reply> replies = new ConcurrentLinkedQueue<>();
    private HttpServer server;
    private ExecutorService executor;
    private String baseUrl;

    @BeforeEach
    void startMockProvider() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            try (exchange) {
                requests.add(new Captured(exchange.getRequestURI().getPath(), json.readTree(exchange.getRequestBody()),
                        exchange.getRequestHeaders().getFirst("Authorization")));
                Reply reply = replies.poll();
                if (reply == null) {
                    send(exchange, 500, "unexpected request");
                    return;
                }
                if (reply.delayMs() > 0) {
                    Thread.sleep(reply.delayMs());
                }
                send(exchange, reply.status(), reply.body());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @AfterEach
    void stopMockProvider() {
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    void chatUsesTextModelAndAuthentication() throws IOException {
        queueChat(200, "今晚吃炒蛋");
        var result = gateway("openai-compat", 5000, 0, "vision-model", null)
                .chat(new AiGatewayService.ChatRequest("system", "user"));
        assertThat(result.error()).isNull();
        assertThat(result.data()).isEqualTo("今晚吃炒蛋");
        assertThat(result.model()).isEqualTo("text-model");
        assertThat(requests).hasSize(1);
        var request = requests.getFirst();
        assertThat(request.path()).isEqualTo(CHAT);
        assertThat(request.authorization()).isEqualTo("Bearer test-key");
        assertThat(request.body().at("/messages/0/role").asText()).isEqualTo("system");
        assertThat(request.body().at("/messages/1/content").asText()).isEqualTo("user");
    }

    @Test
    void respondPreservesPreviousIdToolsAndReplyId() throws IOException {
        queueResponses(200, "resp_current", "好的");
        var tool = json.createObjectNode().put("type", "web_search");
        var result = gateway("openai-responses", 5000, 0, "vision-model", null)
                .respond(new AiGatewayService.ResponsesRequest("resp_previous", "继续", List.of(tool)));
        assertThat(result.error()).isNull();
        assertThat(result.data()).isEqualTo(new AiGatewayService.ResponsesReply("resp_current", "好的"));
        var request = requests.getFirst();
        assertThat(request.path()).isEqualTo(RESPONSES);
        assertThat(request.body().path("previous_response_id").asText()).isEqualTo("resp_previous");
        assertThat(request.body().at("/tools/0")).isEqualTo(tool);
        assertThat(request.body().path("store").booleanValue()).isFalse();
        assertThat(request.body().path("truncation").asText()).isEqualTo("auto");
    }

    @Test
    void localVisionAcceptsArrayTextWithoutApiKeyAndLeavesConfidenceFilteringToRecognition() throws IOException {
        queueChat(200, CANDIDATES);
        var result = gateway("ollama", 5000, 0, "vision-model", null)
                .vision(vision());
        assertThat(result.error()).isNull();
        assertThat(result.data()).isEqualTo(json.readTree(CANDIDATES));
        assertThat(requests).hasSize(1);
        var request = requests.getFirst();
        assertThat(request.authorization()).isNull();
        assertThat(request.path()).isEqualTo(CHAT);
        assertThat(request.body().has("response_format")).isFalse();
        assertThat(request.body().at("/messages/1/content/0/type").asText()).isEqualTo("text");
        assertThat(request.body().at("/messages/1/content/1/image_url/url").asText()).isEqualTo(IMAGE);
        assertThat(request.body().at("/messages/1/content/0/text").asText()).contains(schema().getSchemaNode().toString());
    }

    @Test
    void rejectsInvalidJsonAgainstSchemaAfterAllConfiguredAttempts() throws IOException {
        queueChat(200, "not-json");
        queueChat(200, "[{\"name\":\"番茄\"}]");
        queueChat(200, "{\"unexpected\":true}");
        var result = gateway("openai-compat", 5000, 2, "vision-model", null).vision(vision());
        assertThat(result.error()).isEqualTo(ErrorCode.AI_PARSE_ERROR);
        assertThat(requests).hasSize(3);
        assertThat(requests).extracting(Captured::path).containsExactly(CHAT, CHAT, CHAT);
    }

    @Test
    void retriesServerErrorsAndUsesThirdAttempt() throws IOException {
        queue(503, "unavailable");
        queue(503, "unavailable");
        queueChat(200, CANDIDATES);
        var result = gateway("openai-compat", 5000, 2, "vision-model", "backup").vision(vision());
        assertThat(result.error()).isNull();
        assertThat(result.data()).isEqualTo(json.readTree(CANDIDATES));
        assertThat(requests).hasSize(3);
        assertThat(requests).extracting(Captured::path).containsExactly(CHAT, CHAT, CHAT);
        assertThat(result.model()).isEqualTo("backup");
        assertThat(requests).extracting(request -> request.body().get("model").asText())
                .containsExactly("vision-model", "backup", "backup");
    }

    @Test
    void fallsBackFromResponsesTimeoutToChatCompletions() throws IOException {
        queue(504, "gateway timeout");
        queueChat(200, CANDIDATES);
        var result = gateway("openai-responses", 5000, 2, "vision-model", null).vision(vision());
        assertThat(result.error()).isNull();
        assertThat(result.data()).isEqualTo(json.readTree(CANDIDATES));
        assertThat(requests).hasSize(2);
        assertThat(requests).extracting(Captured::path).containsExactly(RESPONSES, CHAT);
        assertThat(requests.get(0).body().has("text")).isFalse();
        assertThat(requests.getFirst().body().has("previous_response_id")).isFalse();
        assertThat(requests.getFirst().body().at("/input/1/content/1/type").asText()).isEqualTo("input_image");
        assertThat(requests.getFirst().body().at("/input/1/content/1/image_url").asText()).isEqualTo(IMAGE);
        assertThat(requests.get(1).body().has("response_format")).isFalse();
    }

    @Test
    void responsesVisionDecodesArrayAndValidatesSchema() throws IOException {
        queueResponses(200, "resp_vision", CANDIDATES);
        var result = gateway("openai-responses", 5000, 0, "vision-model", null).vision(vision());
        assertThat(result.data()).isEqualTo(json.readTree(CANDIDATES));
        assertThat(requests).extracting(Captured::path).containsExactly(RESPONSES);
    }

    @Test
    void slowProviderExhaustsCallDeadline() {
        queueDelayed(200, 5000, "ignored");
        var result = gateway("openai-compat", 300, 0, "vision-model", null).vision(vision());
        assertThat(result.error()).isEqualTo(ErrorCode.AI_TIMEOUT);
    }

    @Test
    void rejectsMalformedVisionResponseWithoutRetries() throws IOException {
        queue(200, "not-json");
        var result = gateway("openai-compat", 5000, 0, "vision-model", null).vision(vision());
        assertThat(result.error()).isEqualTo(ErrorCode.AI_PARSE_ERROR);
        assertThat(requests).hasSize(1);
    }

    private OpenAICompatibleGateway gateway(String provider, int timeoutMs, int retries, String model, String fallback) {
        String key = provider.equals("ollama") ? "" : "test-key";
        var config = new AIGatewayConfig(provider, baseUrl, key, model, fallback, "text-model", timeoutMs,
                retries, new AIGatewayConfig.Responses(false, "auto"));
        return new OpenAICompatibleGateway(config, json);
    }

    private AiGatewayService.VisionRequest vision() {
        return new AiGatewayService.VisionRequest(IMAGE, "system", "identify visible food", schema());
    }

    private com.networknt.schema.JsonSchema schema() {
        String arraySchema = """
                {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"array","items":{"type":"object","required":["name","confidence"],"properties":{"name":{"type":"string"},"confidence":{"type":"number"}},"additionalProperties":false}}
                """;
        return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(arraySchema);
    }

    private void queueChat(int status, String content) throws IOException {
        queue(status, json.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("content", content))))));
    }

    private void queueResponses(int status, String id, String content) throws IOException {
        queue(status, json.writeValueAsString(Map.of("id", id, "output", List.of(Map.of("type", "message", "content",
                List.of(Map.of("type", "output_text", "text", content)))))));
    }

    private void queue(int status, String body) {
        replies.add(new Reply(status, 0, body));
    }

    private void queueDelayed(int status, int delayMs, String body) {
        replies.add(new Reply(status, delayMs, body));
    }

    private void send(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private record Reply(int status, int delayMs, String body) {}

    private record Captured(String path, JsonNode body, String authorization) {}
}
