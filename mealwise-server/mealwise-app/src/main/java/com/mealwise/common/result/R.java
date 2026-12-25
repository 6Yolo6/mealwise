package com.mealwise.common.result;

public record R<T>(int code, String msg, T data) {
    public static <T> R<T> ok(T data) {
        return new R<>(0, "ok", data);
    }

    public static R<Void> error(ErrorCode error, String message) {
        return new R<>(error.getCode(), message, null);
    }
}
