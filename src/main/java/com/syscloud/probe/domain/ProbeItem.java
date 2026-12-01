package com.syscloud.probe.domain;

/**
 * 批次中一个具体目标的探测任务（ProbeItem），承载状态流转与结果。
 * <p>状态转换约束：PENDING -&gt; RUNNING -&gt; 终态，或 PENDING 直达终态（如 REJECTED）；
 * 终态只允许进入一次，保证完成计数不重复累加。</p>
 */
public class ProbeItem {

    private final ProbeTarget target;
    private volatile ProbeItemStatus status = ProbeItemStatus.PENDING;
    private volatile ProbeResult result;

    public ProbeItem(ProbeTarget target) {
        this.target = target;
    }

    /** 探测项开始执行：PENDING -&gt; RUNNING（只允许一次，重复调用无效）。 */
    public synchronized void markRunning() {
        if (status == ProbeItemStatus.PENDING) {
            this.status = ProbeItemStatus.RUNNING;
        }
    }

    /**
     * 将探测项推进到终态。仅当当前尚未进入终态时生效（PENDING / RUNNING 均可），
     * 重复调用返回 false，保证终态只计一次。
     */
    public synchronized boolean complete(ProbeItemStatus terminalStatus, ProbeResult probeResult) {
        if (isTerminal(status)) {
            return false;
        }
        this.result = probeResult;
        this.status = terminalStatus;
        return true;
    }

    /** 终态判定：PENDING / RUNNING 之外均为终态。 */
    public static boolean isTerminal(ProbeItemStatus status) {
        return status != ProbeItemStatus.PENDING && status != ProbeItemStatus.RUNNING;
    }

    public ProbeTarget getTarget() {
        return target;
    }

    public ProbeItemStatus getStatus() {
        return status;
    }

    public ProbeResult getResult() {
        return result;
    }
}
