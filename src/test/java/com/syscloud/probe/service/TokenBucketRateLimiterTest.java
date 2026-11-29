package com.syscloud.probe.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 令牌桶限流器测试（对应 TC-08 的组件级验证）。
 */
class TokenBucketRateLimiterTest {

    @Test
    void shouldAllowUpToCapacityThenReject() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 0.001);

        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.tryAcquire()).isFalse(); // 桶已空，且补充速率极慢
    }

    @Test
    void shouldRefillTokensOverTime() throws InterruptedException {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1000);

        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.tryAcquire()).isFalse();

        Thread.sleep(50); // 50ms 按 1000/s 速率约补充 50 个令牌，足以回满桶
        assertThat(limiter.tryAcquire()).isTrue();
    }

    @Test
    void eachInstanceHasIndependentState() {
        TokenBucketRateLimiter limiterA = new TokenBucketRateLimiter(1, 0.001);
        TokenBucketRateLimiter limiterB = new TokenBucketRateLimiter(1, 0.001);

        assertThat(limiterA.tryAcquire()).isTrue();
        assertThat(limiterA.tryAcquire()).isFalse();
        // 实例之间互不影响，测试中新建实例即可获得干净状态
        assertThat(limiterB.tryAcquire()).isTrue();
    }

    @Test
    void shouldRejectNonPositiveConfig() {
        assertThatThrownBy(() -> new TokenBucketRateLimiter(0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TokenBucketRateLimiter(1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
