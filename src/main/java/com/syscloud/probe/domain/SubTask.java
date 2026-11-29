package com.syscloud.probe.domain;

/**
 * 单个探测目标的子任务，承载状态流转与结果。
 * <p>状态转换约束：只允许从 PENDING 转换到终态一次，保证完成计数不重复累加。</p>
 */
public class SubTask {

    private final ProbeTarget target;
    private volatile SubTaskStatus status = SubTaskStatus.PENDING;
    private volatile ProbeResult result;

    public SubTask(ProbeTarget target) {
        this.target = target;
    }

    /**
     * 将子任务推进到终态。仅当当前仍处于 PENDING 时生效，重复调用返回 false。
     */
    public synchronized boolean complete(SubTaskStatus terminalStatus, ProbeResult probeResult) {
        if (status != SubTaskStatus.PENDING) {
            return false;
        }
        this.result = probeResult;
        this.status = terminalStatus;
        return true;
    }

    public ProbeTarget getTarget() {
        return target;
    }

    public SubTaskStatus getStatus() {
        return status;
    }

    public ProbeResult getResult() {
        return result;
    }
}
