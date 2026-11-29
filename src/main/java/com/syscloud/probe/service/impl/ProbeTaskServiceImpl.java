package com.syscloud.probe.service.impl;

import com.syscloud.probe.config.ProbeProperties;
import com.syscloud.probe.domain.BatchTask;
import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;
import com.syscloud.probe.domain.SubTask;
import com.syscloud.probe.domain.SubTaskStatus;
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
 * <p>职责边界：本类不直接执行 Socket 连接；探测由 TcpProbeClient 完成，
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

        BatchTask batchTask = new BatchTask(idGenerator.nextTaskId(),
                List.of(new SubTask(toDomain(request.target()))));
        return persistSubmitAndRespond(batchTask);
    }

    @Override
    public SubmitResponse submitBatch(BatchProbeRequest request) {
        requireToken();
        int maxBatchSize = properties.getBatch().getMaxBatchSize();
        if (request.targets().size() > maxBatchSize) {
            throw new InvalidParamException("批量目标数量超限：最多 " + maxBatchSize + " 个");
        }
        request.targets().forEach(this::validateTarget);

        List<SubTask> subTasks = request.targets().stream()
                .map(this::toDomain)
                .map(SubTask::new)
                .toList();
        BatchTask batchTask = new BatchTask(idGenerator.nextTaskId(), subTasks);
        return persistSubmitAndRespond(batchTask);
    }

    @Override
    public TaskStatusResponse getTaskStatus(String taskId) {
        BatchTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
        return toStatusResponse(task);
    }

    private SubmitResponse persistSubmitAndRespond(BatchTask batchTask) {
        taskRepository.save(batchTask);
        SubmitResponse response = new SubmitResponse(batchTask.getTaskId(),
                batchTask.getStatus(), batchTask.getTotalCount()); // 受理时刻快照，恒为 PENDING
        submitSubTasks(batchTask);
        log.info("任务已受理: taskId={}, totalCount={}", batchTask.getTaskId(), batchTask.getTotalCount());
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

    private void submitSubTasks(BatchTask batchTask) {
        for (SubTask subTask : batchTask.getSubTasks()) {
            try {
                probeExecutor.execute(() -> runProbe(batchTask, subTask));
            } catch (RejectedExecutionException ex) {
                // 队列与线程均满：子任务显式标记 REJECTED，保证批次不会永久停留在 RUNNING
                markRejected(batchTask, subTask);
            }
        }
    }

    private void runProbe(BatchTask batchTask, SubTask subTask) {
        batchTask.markRunning();
        ProbeTarget target = subTask.getTarget();
        ProbeResult result = tcpProbeClient.probe(target);
        if (subTask.complete(result.status(), result)) {
            batchTask.recordCompletion(result.status());
        }
        log.info("探测完成: taskId={}, host={}, port={}, status={}, latencyMs={}",
                batchTask.getTaskId(), target.host(), target.port(), result.status(), result.latencyMs());
    }

    private void markRejected(BatchTask batchTask, SubTask subTask) {
        ProbeResult result = new ProbeResult(SubTaskStatus.REJECTED, 0L,
                "线程池与队列已满，子任务被拒绝", Instant.now());
        if (subTask.complete(SubTaskStatus.REJECTED, result)) {
            batchTask.recordCompletion(SubTaskStatus.REJECTED);
        }
        log.warn("子任务被线程池拒绝: taskId={}, host={}, port={}",
                batchTask.getTaskId(), subTask.getTarget().host(), subTask.getTarget().port());
    }

    private ProbeTarget toDomain(ProbeTargetRequest request) {
        return new ProbeTarget(request.host(), request.port(), request.timeoutMs());
    }

    private TaskStatusResponse toStatusResponse(BatchTask task) {
        List<TaskStatusResponse.TargetResultView> results = task.getSubTasks().stream()
                .map(sub -> {
                    ProbeResult result = sub.getResult();
                    return new TaskStatusResponse.TargetResultView(
                            sub.getTarget().host(),
                            sub.getTarget().port(),
                            sub.getStatus(),
                            result == null ? null : result.latencyMs(),
                            result == null ? null : result.errorMessage()
                    );
                })
                .toList();
        return new TaskStatusResponse(
                task.getTaskId(),
                task.getStatus(),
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
