package com.mealwise.common.result;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_PARAM(10001, "参数错误", HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(10002, "请先登录", HttpStatus.UNAUTHORIZED),
    FORBIDDEN(10003, "无权访问", HttpStatus.FORBIDDEN),
    NOT_FOUND(10004, "记录不存在", HttpStatus.NOT_FOUND),
    CONFLICT(10005, "记录已变更，请刷新", HttpStatus.CONFLICT),
    AI_TIMEOUT(20001, "识别超时，请手动输入", HttpStatus.GATEWAY_TIMEOUT),
    FOOD_NOT_FOUND(20002, "请先关联食材词典", HttpStatus.BAD_REQUEST),
    AI_PARSE_ERROR(20003, "无法解析识别结果，请手动输入", HttpStatus.BAD_GATEWAY),
    AI_UNAVAILABLE(20004, "识别服务暂不可用，请手动输入", HttpStatus.SERVICE_UNAVAILABLE),
    STORAGE_UNAVAILABLE(20005, "图片上传失败，请重试或手动输入", HttpStatus.SERVICE_UNAVAILABLE),
    MARKET_UNAVAILABLE(20006, "超市暂不可用，请复制待购清单", HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL_ERROR(50000, "服务异常，请稍后再试", HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
