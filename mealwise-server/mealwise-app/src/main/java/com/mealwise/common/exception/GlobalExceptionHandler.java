package com.mealwise.common.exception;

import com.mealwise.common.result.ErrorCode;
import com.mealwise.common.result.R;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<R<Void>> denied() {
        return ResponseEntity.status(403).body(R.error(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.getMessage()));
    }

    @ExceptionHandler(BizException.class)
    ResponseEntity<R<Void>> business(BizException exception) {
        var error = exception.getErrorCode();
        return ResponseEntity.status(error.getStatus()).body(R.error(error, exception.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<R<Void>> tooLarge() {
        return ResponseEntity.status(413).body(R.error(ErrorCode.INVALID_PARAM, "图片不能超过 10 MB"));
    }

    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class, ServletRequestBindingException.class})
    ResponseEntity<R<Void>> invalid() {
        return ResponseEntity.badRequest().body(R.error(ErrorCode.INVALID_PARAM, "请检查输入参数"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<R<Void>> unexpected(Exception exception) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            var code = error.getStatusCode().value() == 404 ? ErrorCode.NOT_FOUND : ErrorCode.INVALID_PARAM;
            return ResponseEntity.status(error.getStatusCode()).body(R.error(code, code.getMessage()));
        }
        log.error("请求处理异常", exception);
        return ResponseEntity.internalServerError().body(R.error(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage()));
    }
}
