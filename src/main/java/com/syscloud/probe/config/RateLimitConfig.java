package com.syscloud.probe.config;

import com.syscloud.probe.service.TokenBucketRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 限流器装配：参数来自 application.yml，测试可替换。
 */
@Configuration
public class RateLimitConfig {

    @Bean
    public TokenBucketRateLimiter tokenBucketRateLimiter(ProbeProperties properties) {
        ProbeProperties.RateLimit cfg = properties.getRateLimit();
        return new TokenBucketRateLimiter(cfg.getCapacity(), cfg.getRefillRate());
    }
}
