package com.syscloud.probe.exception;

/**
 * 令牌不足，提交请求被限流（HTTP 429）。
 */
public class RateLimitExceededException extends RuntimeException {

    public RateLimitExceededException() {
        super("提交过于频繁，请求被限流");
    }
}
