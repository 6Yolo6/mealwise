package com.mealwise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.JsonSchema;
import java.util.List;

public interface AiGatewayService {
    AiResult<JsonNode> vision(VisionRequest request);

    AiResult<String> chat(ChatRequest request);

    AiResult<ResponsesReply> respond(ResponsesRequest request);

    record VisionRequest(String imageUrl, String systemPrompt, String userPrompt, JsonSchema outputSchema) {}

    record ChatRequest(String systemPrompt, String userPrompt) {}

    record ResponsesRequest(String previousResponseId, String input, List<JsonNode> tools) {}

    record ResponsesReply(String id, String text) {}
}
