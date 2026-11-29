package com.syscloud.probe.dto;

import com.syscloud.probe.domain.BatchStatus;
import com.syscloud.probe.domain.SubTaskStatus;

import java.time.Instant;
import java.util.List;

/**
 * 任务状态及探测结果查询响应。
 */
public record TaskStatusResponse(
        String taskId,
        BatchStatus status,
        int totalCount,
        int completedCount,
        int successCount,
        int failedCount,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        List<TargetResultView> results
) {

    /**
     * 单个目标的探测结果视图。
     */
    public record TargetResultView(
            String host,
            int port,
            SubTaskStatus status,
            Long latencyMs,
            String errorMessage
    ) {
    }
}
