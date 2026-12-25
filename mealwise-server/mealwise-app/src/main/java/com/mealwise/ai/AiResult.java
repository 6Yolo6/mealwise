package com.mealwise.ai;

import com.mealwise.common.result.ErrorCode;

public record AiResult<T>(T data, String model, String rawResponse, ErrorCode error) {
    public static <T> AiResult<T> failure(ErrorCode error) {
        return new AiResult<>(null, null, null, error);
    }
}
