package com.syscloud.probe.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * 单个探测目标请求参数。
 */
public record ProbeTargetRequest(

        @NotBlank(message = "host 不能为空")
        String host,

        @Min(value = 1, message = "port 必须在 1~65535 之间")
        @Max(value = 65535, message = "port 必须在 1~65535 之间")
        int port,

        @Min(value = 1, message = "timeoutMs 必须为正数")
        long timeoutMs
) {
}
