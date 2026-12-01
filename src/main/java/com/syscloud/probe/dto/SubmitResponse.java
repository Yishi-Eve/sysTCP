package com.syscloud.probe.dto;

import com.syscloud.probe.domain.ProbeTaskStatus;

/**
 * 任务提交成功响应。
 */
public record SubmitResponse(
        String taskId,
        ProbeTaskStatus status,
        int totalCount
) {
}
