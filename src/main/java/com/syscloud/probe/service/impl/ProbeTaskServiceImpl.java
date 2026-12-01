package com.syscloud.probe.service.impl;

import com.syscloud.probe.config.ProbeProperties;
import com.syscloud.probe.domain.ProbeItem;
import com.syscloud.probe.domain.ProbeItemStatus;
import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;
import com.syscloud.probe.domain.ProbeTask;
import com.syscloud.probe.domain.ProbeTaskStatus;
import com.syscloud.probe.dto.BatchProbeRequest;
import com.syscloud.probe.dto.ProbeTargetRequest;
import com.syscloud.probe.dto.SingleProbeRequest;
import com.syscloud.probe.dto.SubmitResponse;
import com.syscloud.probe.dto.TaskStatusResponse;
import com.syscloud.probe.exception.InvalidParamException;
import com.syscloud.probe.exception.RateLimitExceededException;
import com.syscloud.probe.exception.TaskNotFoundException;
import com.syscloud.probe.probe.TcpProbeClient;
import com.syscloud.probe.repository.TaskRepository;
import com.syscloud.probe.service.IdGenerator;
import com.syscloud.probe.service.ProbeTaskService;
import com.syscloud.probe.service.TokenBucketRateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 任务编排实现：限流 -> 校验 -> 创建任务 -> 提交线程池 -> 结果聚合。
 * <p>任务模型：ProbeTask 表示一次提交形成的批次；ProbeItem 表示批次中一个具体目标的探测任务。
 * 职责边界：本类不直接执行 Socket 连接；探测由 TcpProbeClient 完成，
 * 调度与排队规模由有界线程池约束。</p>
 */
@Service
public class ProbeTaskServiceImpl implements ProbeTaskService {

    private static final Logger log = LoggerFactory.getLogger(ProbeTaskServiceImpl.class);

    private final TaskRepository taskRepository;
    private final IdGenerator idGenerator;
    private final ThreadPoolExecutor probeExecutor;
    private final TokenBucketRateLimiter rateLimiter;
    private final TcpProbeClient tcpProbeClient;
    private final ProbeProperties properties;

    public ProbeTaskServiceImpl(TaskRepository taskRepository,
                                IdGenerator idGenerator,
                                ThreadPoolExecutor probeExecutor,
                                TokenBucketRateLimiter rateLimiter,
                                TcpProbeClient tcpProbeClient,
                                ProbeProperties properties) {
        this.taskRepository = taskRepository;
        this.idGenerator = idGenerator;
        this.probeExecutor = probeExecutor;
        this.rateLimiter = rateLimiter;
        this.tcpProbeClient = tcpProbeClient;
        this.properties = properties;
    }

    @Override
    public SubmitResponse submitSingle(SingleProbeRequest request) {
        requireToken();
        validateTarget(request.target());

        ProbeTask probeTask = new ProbeTask(idGenerator.nextTaskId(),
                List.of(new ProbeItem(toDomain(request.target()))));
        return persistSubmitAndRespond(probeTask);
    }

    @Override
    public SubmitResponse submitBatch(BatchProbeRequest request) {
        requireToken();
        int maxBatchSize = properties.getBatch().getMaxBatchSize();
        if (request.targets().size() > maxBatchSize) {
            throw new InvalidParamException("批量目标数量超限：最多 " + maxBatchSize + " 个");
        }
        request.targets().forEach(this::validateTarget);

        List<ProbeItem> probeItems = request.targets().stream()
                .map(this::toDomain)
                .map(ProbeItem::new)
                .toList();
        ProbeTask probeTask = new ProbeTask(idGenerator.nextTaskId(), probeItems);
        return persistSubmitAndRespond(probeTask);
    }

    @Override
    public TaskStatusResponse getTaskStatus(String taskId) {
        ProbeTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
        return toStatusResponse(task);
    }

    private SubmitResponse persistSubmitAndRespond(ProbeTask probeTask) {
        taskRepository.save(probeTask);
        SubmitResponse response = new SubmitResponse(probeTask.getTaskId(),
                probeTask.getStatus(), probeTask.getTotalCount()); // 受理时刻快照，恒为 PENDING
        try {
            submitItems(probeTask);
        } catch (RuntimeException ex) {
            // 任务级异常：无法正常完成，任务置为 FAILED（终态）后再向上抛出，由统一异常处理映射 500
            probeTask.markFailed();
            log.error("任务编排异常，任务置为 FAILED: taskId={}", probeTask.getTaskId(), ex);
            throw ex;
        }
        log.info("任务已受理: taskId={}, totalCount={}", probeTask.getTaskId(), probeTask.getTotalCount());
        return response;
    }

    private void requireToken() {
        if (!rateLimiter.tryAcquire()) {
            throw new RateLimitExceededException();
        }
    }

    private void validateTarget(ProbeTargetRequest target) {
        long min = properties.getTimeout().getMinTimeoutMs();
        long max = properties.getTimeout().getMaxTimeoutMs();
        if (target.timeoutMs() < min || target.timeoutMs() > max) {
            throw new InvalidParamException("timeoutMs 须在 " + min + "~" + max + " 之间");
        }
    }

    private void submitItems(ProbeTask probeTask) {
        for (ProbeItem probeItem : probeTask.getProbeItems()) {
            try {
                probeExecutor.execute(() -> runProbe(probeTask, probeItem));
            } catch (RejectedExecutionException ex) {
                // 队列与线程均满：探测项显式标记 REJECTED（REJECTED 同样属于 ProbeItem 的终态），
                // 保证 ProbeTask 不会因漏记探测项而永久停留在 RUNNING
                markRejected(probeTask, probeItem);
            }
        }
    }

    private void runProbe(ProbeTask probeTask, ProbeItem probeItem) {
        probeTask.markRunning();
        probeItem.markRunning(); // ProbeItem 状态：正在进行 TCP 连接
        ProbeTarget target = probeItem.getTarget();
        ProbeResult result = tcpProbeClient.probe(target);
        if (probeItem.complete(result.status(), result)) {
            probeTask.recordCompletion(result.status());
        }
        log.info("探测完成: taskId={}, host={}, port={}, status={}, latencyMs={}",
                probeTask.getTaskId(), target.host(), target.port(), result.status(), result.latencyMs());
    }

    private void markRejected(ProbeTask probeTask, ProbeItem probeItem) {
        ProbeResult result = new ProbeResult(ProbeItemStatus.REJECTED, 0L,
                "线程池与队列已满，探测项被拒绝", Instant.now());
        if (probeItem.complete(ProbeItemStatus.REJECTED, result)) {
            probeTask.recordCompletion(ProbeItemStatus.REJECTED);
        }
        log.warn("探测项被线程池拒绝: taskId={}, host={}, port={}",
                probeTask.getTaskId(), probeItem.getTarget().host(), probeItem.getTarget().port());
    }

    private ProbeTarget toDomain(ProbeTargetRequest request) {
        return new ProbeTarget(request.host(), request.port(), request.timeoutMs());
    }

    private TaskStatusResponse toStatusResponse(ProbeTask task) {
        // 先读取任务状态（volatile 读）再构建逐项视图：
        // 若任务已 COMPLETED，探测项必然已进入终态，此处读取可保证看到终态值，
        // 避免"任务 COMPLETED 但逐项状态仍为 RUNNING/PENDING"的撕裂快照。
        ProbeTaskStatus status = task.getStatus();
        List<TaskStatusResponse.ItemResultView> results = task.getProbeItems().stream()
                .map(item -> {
                    ProbeResult result = item.getResult();
                    return new TaskStatusResponse.ItemResultView(
                            item.getTarget().host(),
                            item.getTarget().port(),
                            item.getStatus(),
                            result == null ? null : result.latencyMs(),
                            result == null ? null : result.errorMessage()
                    );
                })
                .toList();
        return new TaskStatusResponse(
                task.getTaskId(),
                status,
                task.getTotalCount(),
                task.getCompletedCount(),
                task.getSuccessCount(),
                task.getFailedCount(),
                task.getCreatedAt(),
                task.getStartedAt(),
                task.getFinishedAt(),
                results
        );
    }
}
