package com.syscloud.probe.service.impl;

import com.syscloud.probe.domain.BatchStatus;
import com.syscloud.probe.domain.BatchTask;
import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;
import com.syscloud.probe.domain.SubTask;
import com.syscloud.probe.dto.BatchProbeRequest;
import com.syscloud.probe.dto.ProbeTargetRequest;
import com.syscloud.probe.dto.SingleProbeRequest;
import com.syscloud.probe.dto.SubmitResponse;
import com.syscloud.probe.dto.TaskStatusResponse;
import com.syscloud.probe.exception.TaskNotFoundException;
import com.syscloud.probe.repository.TaskRepository;
import com.syscloud.probe.service.IdGenerator;
import com.syscloud.probe.service.ProbeTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 任务编排实现。
 * <p>TODO（后续开发步骤）：
 * <ul>
 *   <li>1. 入口令牌桶限流：令牌不足返回 429</li>
 *   <li>2. 有界 ThreadPoolExecutor 提交子任务，拒绝时标记 REJECTED</li>
 *   <li>3. 接入 TcpProbeClient 执行探测，完成后回调 recordCompletion</li>
 * </ul>
 */
@Service
public class ProbeTaskServiceImpl implements ProbeTaskService {

    private static final Logger log = LoggerFactory.getLogger(ProbeTaskServiceImpl.class);

    private final TaskRepository taskRepository;
    private final IdGenerator idGenerator;

    public ProbeTaskServiceImpl(TaskRepository taskRepository, IdGenerator idGenerator) {
        this.taskRepository = taskRepository;
        this.idGenerator = idGenerator;
    }

    @Override
    public SubmitResponse submitSingle(SingleProbeRequest request) {
        // TODO: 接入令牌桶限流（429）与后台线程池执行
        ProbeTargetRequest t = request.target();
        List<SubTask> subTasks = List.of(new SubTask(toDomain(t)));
        return persistAndRespond(subTasks);
    }

    @Override
    public SubmitResponse submitBatch(BatchProbeRequest request) {
        // TODO: 接入令牌桶限流（429）与后台线程池执行
        List<SubTask> subTasks = request.targets().stream()
                .map(this::toDomain)
                .map(SubTask::new)
                .toList();
        return persistAndRespond(subTasks);
    }

    @Override
    public TaskStatusResponse getTaskStatus(String taskId) {
        BatchTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
        return toStatusResponse(task);
    }

    private SubmitResponse persistAndRespond(List<SubTask> subTasks) {
        String taskId = idGenerator.nextTaskId();
        BatchTask batchTask = new BatchTask(taskId, subTasks);
        taskRepository.save(batchTask);
        log.info("任务已受理: taskId={}, totalCount={}", taskId, batchTask.getTotalCount());
        return new SubmitResponse(taskId, batchTask.getStatus(), batchTask.getTotalCount());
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
