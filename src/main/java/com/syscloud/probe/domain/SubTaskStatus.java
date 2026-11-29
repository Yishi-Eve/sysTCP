package com.syscloud.probe.domain;

/**
 * 子任务（单个探测目标）状态。除 PENDING 外均为终态。
 */
public enum SubTaskStatus {
    /** 等待线程池执行。 */
    PENDING,
    /** TCP 连接建立成功。 */
    SUCCESS,
    /** 在设定连接超时时间内未完成建连。 */
    TIMEOUT,
    /** 目标端口拒绝连接或连接失败被归类为拒绝。 */
    REFUSED,
    /** 其他网络或 I/O 异常。 */
    ERROR,
    /** 线程池拒绝接收该子任务。 */
    REJECTED
}
