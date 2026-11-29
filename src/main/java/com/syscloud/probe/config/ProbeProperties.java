package com.syscloud.probe.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 探测服务的关键工程参数，均外置到 application.yml，便于测试时调整。
 */
@ConfigurationProperties(prefix = "probe")
public class ProbeProperties {

    private final Timeout timeout = new Timeout();
    private final Batch batch = new Batch();
    private final Executor executor = new Executor();
    private final RateLimit rateLimit = new RateLimit();

    public Timeout getTimeout() {
        return timeout;
    }

    public Batch getBatch() {
        return batch;
    }

    public Executor getExecutor() {
        return executor;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    /** 连接超时参数边界。 */
    public static class Timeout {
        /** 允许的最小连接超时（毫秒）。 */
        private long minTimeoutMs = 100;
        /** 允许的最大连接超时（毫秒）。 */
        private long maxTimeoutMs = 30000;

        public long getMinTimeoutMs() {
            return minTimeoutMs;
        }

        public void setMinTimeoutMs(long minTimeoutMs) {
            this.minTimeoutMs = minTimeoutMs;
        }

        public long getMaxTimeoutMs() {
            return maxTimeoutMs;
        }

        public void setMaxTimeoutMs(long maxTimeoutMs) {
            this.maxTimeoutMs = maxTimeoutMs;
        }
    }

    /** 批量提交参数。 */
    public static class Batch {
        /** 单次批量提交允许的最大目标数量。 */
        private int maxBatchSize = 50;

        public int getMaxBatchSize() {
            return maxBatchSize;
        }

        public void setMaxBatchSize(int maxBatchSize) {
            this.maxBatchSize = maxBatchSize;
        }
    }

    /** 后台探测线程池参数（有界队列 + 明确拒绝策略）。 */
    public static class Executor {
        private int corePoolSize = 10;
        private int maxPoolSize = 20;
        private int queueCapacity = 100;
        private long keepAliveSeconds = 60;

        public int getCorePoolSize() {
            return corePoolSize;
        }

        public void setCorePoolSize(int corePoolSize) {
            this.corePoolSize = corePoolSize;
        }

        public int getMaxPoolSize() {
            return maxPoolSize;
        }

        public void setMaxPoolSize(int maxPoolSize) {
            this.maxPoolSize = maxPoolSize;
        }

        public int getQueueCapacity() {
            return queueCapacity;
        }

        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }

        public long getKeepAliveSeconds() {
            return keepAliveSeconds;
        }

        public void setKeepAliveSeconds(long keepAliveSeconds) {
            this.keepAliveSeconds = keepAliveSeconds;
        }
    }

    /** 入口令牌桶限流参数。 */
    public static class RateLimit {
        /** 令牌桶容量。 */
        private int capacity = 10;
        /** 令牌补充速率（个/秒）。 */
        private double refillRate = 5.0;

        public int getCapacity() {
            return capacity;
        }

        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }

        public double getRefillRate() {
            return refillRate;
        }

        public void setRefillRate(double refillRate) {
            this.refillRate = refillRate;
        }
    }
}
