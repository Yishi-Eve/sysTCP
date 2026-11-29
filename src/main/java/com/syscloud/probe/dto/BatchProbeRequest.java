package com.syscloud.probe.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 批量探测任务提交请求。
 */
public record BatchProbeRequest(

        @Valid
        @NotEmpty(message = "targets 不能为空")
        @Size(max = 50, message = "单次批量提交最多 50 个目标")
        List<ProbeTargetRequest> targets
) {
}
