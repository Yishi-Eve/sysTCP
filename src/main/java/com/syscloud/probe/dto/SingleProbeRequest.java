package com.syscloud.probe.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 单目标探测任务提交请求。
 */
public record SingleProbeRequest(

        @Valid
        @NotNull(message = "探测目标不能为空")
        ProbeTargetRequest target
) {

    /**
     * 便捷构造：host/port/timeout 顶层形式。
     */
    public static SingleProbeRequest of(String host, int port, long timeoutMs) {
        return new SingleProbeRequest(new ProbeTargetRequest(host, port, timeoutMs));
    }
}
