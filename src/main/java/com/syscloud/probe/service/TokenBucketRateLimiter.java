package com.syscloud.probe.service;

/**
 * 单实例内存令牌桶限流器：控制任务提交接口的请求进入速率。
 * <p>与线程池分属两个控制点：令牌桶限制“进入速率”，线程池限制“后台执行与排队规模”。
 * 每个实例独立计数，测试中新建实例即可获得干净的桶状态。</p>
 */
public class TokenBucketRateLimiter {

    private final double capacity;
    private final double refillRate;
    private double tokens;
    private long lastRefillNanos;

    /**
     * @param capacity   令牌桶容量（允许的最大突发请求数）
     * @param refillRate 令牌补充速率（个/秒）
     */
    public TokenBucketRateLimiter(double capacity, double refillRate) {
        if (capacity <= 0 || refillRate <= 0) {
            throw new IllegalArgumentException("capacity 与 refillRate 必须为正数");
        }
        this.capacity = capacity;
        this.refillRate = refillRate;
        this.tokens = capacity;
        this.lastRefillNanos = System.nanoTime();
    }

    /**
     * 尝试消耗 1 个令牌。令牌不足时返回 false（对应 HTTP 429）。
     */
    public synchronized boolean tryAcquire() {
        refill();
        if (tokens >= 1) {
            tokens -= 1;
            return true;
        }
        return false;
    }

    private void refill() {
        long now = System.nanoTime();
        double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
        tokens = Math.min(capacity, tokens + elapsedSeconds * refillRate);
        lastRefillNanos = now;
    }
}
