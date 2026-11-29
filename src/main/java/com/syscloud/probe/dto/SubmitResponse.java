package com.syscloud.probe.dto;

import com.syscloud.probe.domain.BatchStatus;

/**
 * 任务提交成功响应。
 */
public record SubmitResponse(
        String taskId,
        BatchStatus status,
        int totalCount
) {
}
