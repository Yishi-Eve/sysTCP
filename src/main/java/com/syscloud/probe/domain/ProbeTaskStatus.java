package com.syscloud.probe.domain;

/**
 * ProbeTask（一次提交形成的批次）状态。
 * <p>COMPLETED 表示所有 ProbeItem 均已进入终态，不代表全部探测成功；
 * FAILED 表示任务级异常，无法正常完成。</p>
 */
public enum ProbeTaskStatus {
    /** 任务已经创建，尚未开始执行。 */
    PENDING,
    /** 至少一个探测项正在执行，或者仍有探测项等待执行。 */
    RUNNING,
    /** 所有探测项均已进入终态。 */
    COMPLETED,
    /** 任务级异常（如任务创建、存储或汇总过程中出现无法恢复的服务端异常），无法正常完成。 */
    FAILED
}
