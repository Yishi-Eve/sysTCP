package com.syscloud.probe.domain;

import java.time.Instant;

/**
 * 单个目标的探测结果（不可变值对象）。
 *
 * @param status       探测结果状态
 * @param latencyMs    探测耗时（毫秒）
 * @param errorMessage 失败原因摘要，成功时为 null
 * @param checkedAt    探测完成时间
 */
public record ProbeResult(ProbeItemStatus status, long latencyMs, String errorMessage, Instant checkedAt) {
}
