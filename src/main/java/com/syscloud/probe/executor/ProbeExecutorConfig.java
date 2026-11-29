package com.syscloud.probe.executor;

import com.syscloud.probe.config.ProbeProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 后台探测线程池配置：有界队列 + 明确拒绝策略（AbortPolicy）。
 * <p>不使用无界队列：避免任务无限堆积占用内存，也保证 maximumPoolSize 语义清晰。
 * 应用关闭时通过 destroyMethod=shutdown 优雅停止。</p>
 */
@Configuration
public class ProbeExecutorConfig {

    @Bean(destroyMethod = "shutdown")
    public ThreadPoolExecutor probeExecutor(ProbeProperties properties) {
        ProbeProperties.Executor cfg = properties.getExecutor();
        AtomicInteger threadSeq = new AtomicInteger();
        ThreadFactory threadFactory = task -> {
            Thread thread = new Thread(task, "probe-worker-" + threadSeq.incrementAndGet());
            return thread;
        };
        return new ThreadPoolExecutor(
                cfg.getCorePoolSize(),
                cfg.getMaxPoolSize(),
                cfg.getKeepAliveSeconds(),
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(cfg.getQueueCapacity()),
                threadFactory,
                new ThreadPoolExecutor.AbortPolicy());
    }
}
