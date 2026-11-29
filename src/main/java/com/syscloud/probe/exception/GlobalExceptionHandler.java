package com.syscloud.probe.exception;

import com.syscloud.probe.exception.InvalidParamException;
import com.syscloud.probe.exception.RateLimitExceededException;
import com.syscloud.probe.exception.TaskNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Map;

/**
 * 统一异常处理：将业务异常和参数校验异常映射为约定的 HTTP 状态码。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 参数校验失败：400。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .toList();
        log.warn("参数校验失败: {}", errors);
        return ResponseEntity.badRequest().body(Map.of(
                "status", HttpStatus.BAD_REQUEST.value(),
                "errors", errors
        ));
    }

    /** taskId 不存在：404。 */
    @ExceptionHandler(TaskNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleTaskNotFound(TaskNotFoundException ex) {
        log.warn("任务不存在: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                "status", HttpStatus.NOT_FOUND.value(),
                "errors", List.of(ex.getMessage())
        ));
    }

    /** 业务参数越界：400。 */
    @ExceptionHandler(InvalidParamException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidParam(InvalidParamException ex) {
        log.warn("业务参数越界: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(Map.of(
                "status", HttpStatus.BAD_REQUEST.value(),
                "errors", List.of(ex.getMessage())
        ));
    }

    /** 令牌不足被限流：429，附带 Retry-After。 */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimit(RateLimitExceededException ex) {
        log.warn("请求被限流: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(Map.of(
                        "status", HttpStatus.TOO_MANY_REQUESTS.value(),
                        "errors", List.of(ex.getMessage())
                ));
    }

    /** 未预期的服务端错误：500。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        log.error("未预期的服务端错误", ex);
        return ResponseEntity.internalServerError().body(Map.of(
                "status", HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "errors", List.of("服务内部错误")
        ));
    }
}
