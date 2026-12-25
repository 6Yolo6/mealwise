package com.mealwise.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("ai")
public record AIGatewayConfig(
        @NotBlank @Pattern(regexp = "openai-compat|openai-responses|ollama|vllm|lm-studio") String provider,
        @NotBlank @Pattern(regexp = "https?://.+") String baseUrl,
        String apiKey,
        @NotBlank String visionModel,
        String visionFallback,
        @NotBlank String textModel,
        @Min(1) int timeoutMs,
        @Min(0) @Max(5) int maxRetries,
        @Valid @NotNull Responses responses) {
    public record Responses(boolean store, @Pattern(regexp = "auto|disabled") String truncation) {}

    public String endpoint(boolean useResponses) {
        String base = baseUrl.replaceFirst("/+$", "");
        return base + (base.endsWith("/v1") ? "" : "/v1") + (useResponses ? "/responses" : "/chat/completions");
    }
}
