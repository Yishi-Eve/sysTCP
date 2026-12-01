package com.syscloud.probe.dto;

import com.syscloud.probe.domain.ProbeItemStatus;
import com.syscloud.probe.domain.ProbeTaskStatus;

import java.time.Instant;
import java.util.List;

/**
 * 任务状态及逐项探测结果查询响应。
 */
public record TaskStatusResponse(
        String taskId,
        ProbeTaskStatus status,
        int totalCount,
        int completedCount,
        int successCount,
        int failedCount,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        List<ItemResultView> results
) {

    /**
     * 单个探测项（ProbeItem）的结果视图。
     */
    public record ItemResultView(
            String host,
            int port,
            ProbeItemStatus status,
            Long latencyMs,
            String errorMessage
    ) {
    }
}
