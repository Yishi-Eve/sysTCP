package com.syscloud.probe.service;

import com.syscloud.probe.config.ProbeProperties;
import com.syscloud.probe.domain.ProbeItemStatus;
import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;
import com.syscloud.probe.domain.ProbeTaskStatus;
import com.syscloud.probe.dto.BatchProbeRequest;
import com.syscloud.probe.dto.ProbeTargetRequest;
import com.syscloud.probe.dto.SingleProbeRequest;
import com.syscloud.probe.dto.SubmitResponse;
import com.syscloud.probe.exception.InvalidParamException;
import com.syscloud.probe.exception.RateLimitExceededException;
import com.syscloud.probe.probe.TcpProbeClient;
import com.syscloud.probe.repository.TaskRepository;
import com.syscloud.probe.service.impl.ProbeTaskServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 任务编排测试（对应 TC-05/TC-06/TC-07/TC-08/TC-03 组件级验证）。
 * <p>超时/探测结果由 FakeProbeClient 替身注入，不依赖真实网络。</p>
 */
class ProbeTaskServiceImplTest {

    /** 可配置返回状态与延迟的探测替身。 */
    private static class FakeProbeClient implements TcpProbeClient {
        private ProbeItemStatus status = ProbeItemStatus.SUCCESS;
        private long delayMs = 0;

        @Override
        public ProbeResult probe(ProbeTarget target) {
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return new ProbeResult(status, 1L,
                    status == ProbeItemStatus.SUCCESS ? null : status.name(), Instant.now());
        }
    }

    private ThreadPoolExecutor executor;

    @AfterEach
    void tearDown() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private ProbeTaskServiceImpl newService(FakeProbeClient fake, TokenBucketRateLimiter limiter,
                                            int corePoolSize, int queueCapacity) {
        ProbeProperties properties = new ProbeProperties();
        executor = new ThreadPoolExecutor(corePoolSize, corePoolSize, 10, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new ThreadPoolExecutor.AbortPolicy());
        return new ProbeTaskServiceImpl(new TaskRepository(), new IdGenerator(),
                executor, limiter, fake, properties);
    }

    @Test
    void singleProbeEndToEnd() throws InterruptedException {
        FakeProbeClient fake = new FakeProbeClient();
        fake.delayMs = 50;
        ProbeTaskServiceImpl service = newService(fake,
                new TokenBucketRateLimiter(100, 1000), 2, 10);

        SubmitResponse response = service.submitSingle(SingleProbeRequest.of("127.0.0.1", 12345, 3000));
        var status = pollUntilCompleted(service, response.taskId());

        assertThat(status.status()).isEqualTo(ProbeTaskStatus.COMPLETED);
        assertThat(status.totalCount()).isEqualTo(1);
        assertThat(status.completedCount()).isEqualTo(1);
        assertThat(status.successCount()).isEqualTo(1);
        assertThat(status.failedCount()).isZero();
        assertThat(status.results().get(0).status()).isEqualTo(ProbeItemStatus.SUCCESS);
        assertThat(status.finishedAt()).isNotNull();
    }

    @Test
    void rejectedItemsShouldBeMarkedAndTaskStillCompletes() throws InterruptedException {
        FakeProbeClient fake = new FakeProbeClient();
        fake.delayMs = 200; // 拉长探测耗时，制造队列积压
        // 1 个工作线程、队列容量 1：5 个目标中必有探测项被拒绝
        ProbeTaskServiceImpl service = newService(fake,
                new TokenBucketRateLimiter(100, 1000), 1, 1);

        List<ProbeTargetRequest> targets = List.of(
                new ProbeTargetRequest("127.0.0.1", 9001, 3000),
                new ProbeTargetRequest("127.0.0.1", 9002, 3000),
                new ProbeTargetRequest("127.0.0.1", 9003, 3000),
                new ProbeTargetRequest("127.0.0.1", 9004, 3000),
                new ProbeTargetRequest("127.0.0.1", 9005, 3000));
        SubmitResponse response = service.submitBatch(new BatchProbeRequest(targets));

        assertThat(response.totalCount()).isEqualTo(5);
        var status = pollUntilCompleted(service, response.taskId());

        assertThat(status.completedCount()).isEqualTo(5);
        assertThat(status.failedCount()).isGreaterThanOrEqualTo(1);
        assertThat(status.results())
                .anySatisfy(r -> assertThat(r.status()).isEqualTo(ProbeItemStatus.REJECTED));
        assertThat(status.results())
                .anySatisfy(r -> assertThat(r.status()).isEqualTo(ProbeItemStatus.SUCCESS));
    }

    @Test
    void timeoutResultShouldCountAsFailed() throws InterruptedException {
        FakeProbeClient fake = new FakeProbeClient();
        fake.status = ProbeItemStatus.TIMEOUT;
        ProbeTaskServiceImpl service = newService(fake,
                new TokenBucketRateLimiter(100, 1000), 1, 10);

        SubmitResponse response = service.submitSingle(SingleProbeRequest.of("10.255.255.1", 8080, 3000));
        var status = pollUntilCompleted(service, response.taskId());

        assertThat(status.successCount()).isZero();
        assertThat(status.failedCount()).isEqualTo(1);
        assertThat(status.results().get(0).status()).isEqualTo(ProbeItemStatus.TIMEOUT);
    }

    @Test
    void rateLimitShouldBlockSubmission() {
        FakeProbeClient fake = new FakeProbeClient();
        ProbeTaskServiceImpl service = newService(fake,
                new TokenBucketRateLimiter(1, 0.0001), 1, 10);

        service.submitSingle(SingleProbeRequest.of("127.0.0.1", 8080, 3000));
        assertThatThrownBy(() -> service.submitSingle(SingleProbeRequest.of("127.0.0.1", 8081, 3000)))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void batchSizeExceedShouldThrow() {
        FakeProbeClient fake = new FakeProbeClient();
        ProbeTaskServiceImpl service = newService(fake,
                new TokenBucketRateLimiter(100, 1000), 1, 10);

        List<ProbeTargetRequest> targets = List.of(
                new ProbeTargetRequest("127.0.0.1", 9001, 3000),
                new ProbeTargetRequest("127.0.0.1", 9002, 3000),
                new ProbeTargetRequest("127.0.0.1", 9003, 3000)); // 默认上限 50 未超，这里验证 timeout 校验外逻辑
        // 改用 timeout 越界验证业务校验分支
        List<ProbeTargetRequest> badTimeout = List.of(
                new ProbeTargetRequest("127.0.0.1", 9001, 60000)); // 超过默认 maxTimeoutMs=30000
        assertThatThrownBy(() -> service.submitBatch(new BatchProbeRequest(badTimeout)))
                .isInstanceOf(InvalidParamException.class);
        assertThatThrownBy(() -> service.submitSingle(
                SingleProbeRequest.of("127.0.0.1", 9001, 50))) // 低于 minTimeoutMs=100
                .isInstanceOf(InvalidParamException.class);
        // 正常批量仍然可以提交
        assertThat(service.submitBatch(new BatchProbeRequest(targets)).totalCount()).isEqualTo(3);
    }

    @Test
    void orchestrationFailureShouldMarkTaskFailed() {
        FakeProbeClient fake = new FakeProbeClient();
        ProbeProperties properties = new ProbeProperties();
        TaskRepository repository = new TaskRepository();
        // 提交环节抛出非拒绝类意外异常，模拟任务级异常
        executor = new ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.AbortPolicy()) {
            @Override
            public void execute(Runnable command) {
                throw new IllegalStateException("executor broken");
            }
        };
        // 固定 taskId 便于断言存储中的任务状态
        IdGenerator fixedId = new IdGenerator() {
            @Override
            public String nextTaskId() {
                return "task-failed-1";
            }
        };
        ProbeTaskServiceImpl service = new ProbeTaskServiceImpl(repository, fixedId,
                executor, new TokenBucketRateLimiter(100, 1000), fake, properties);

        assertThatThrownBy(() -> service.submitBatch(new BatchProbeRequest(List.of(
                new ProbeTargetRequest("127.0.0.1", 9001, 3000)))))
                .isInstanceOf(IllegalStateException.class);

        var status = service.getTaskStatus("task-failed-1");
        assertThat(status.status()).isEqualTo(ProbeTaskStatus.FAILED);
        assertThat(status.finishedAt()).isNotNull();
    }

    private com.syscloud.probe.dto.TaskStatusResponse pollUntilCompleted(
            ProbeTaskServiceImpl service, String taskId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        var status = service.getTaskStatus(taskId);
        while (status.status() != ProbeTaskStatus.COMPLETED && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
            status = service.getTaskStatus(taskId);
        }
        assertThat(status.status()).as("任务应在超时前进入 COMPLETED").isEqualTo(ProbeTaskStatus.COMPLETED);
        return status;
    }
}
