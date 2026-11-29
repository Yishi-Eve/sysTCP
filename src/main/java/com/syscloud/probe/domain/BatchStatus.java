package com.syscloud.probe.domain;

/**
 * 批次任务状态。
 * <p>COMPLETED 表示所有子任务均已进入终态，不代表全部探测成功。</p>
 */
public enum BatchStatus {
    /** 任务已创建，尚未开始执行或仍在等待调度。 */
    PENDING,
    /** 至少一个子任务已开始，且仍有子任务未进入终态。 */
    RUNNING,
    /** 所有子任务均已进入终态。 */
    COMPLETED
}
