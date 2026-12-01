package com.syscloud.probe.domain;

/**
 * ProbeItem（批次中一个具体目标的探测任务）状态。
 * <p>RUNNING 为进行中状态，其余（SUCCESS / TIMEOUT / REFUSED / ERROR / REJECTED）均为终态；
 * REJECTED 同样属于终态，不影响批次最终进入 COMPLETED。</p>
 */
public enum ProbeItemStatus {
    /** 等待线程池执行。 */
    PENDING,
    /** 正在进行 TCP 连接。 */
    RUNNING,
    /** TCP 连接建立成功。 */
    SUCCESS,
    /** 在设定连接超时时间内未完成建连。 */
    TIMEOUT,
    /** 目标端口拒绝连接或连接失败被归类为拒绝。 */
    REFUSED,
    /** 其他网络或 I/O 异常。 */
    ERROR,
    /** 服务端线程池拒绝接收该探测项。 */
    REJECTED
}
