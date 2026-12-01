package com.syscloud.probe.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ProbeTask 聚合模型：一次提交形成的批次，一个 taskId 对应一批探测目标（ProbeItem）。
 * <p>批次状态由 ProbeItem 终态计数驱动：全部 ProbeItem 进入终态后置为 COMPLETED；
 * 编排层出现任务级异常时置为 FAILED，不再随探测项完成而变更。</p>
 */
public class ProbeTask {

    private final String taskId;
    private final List<ProbeItem> probeItems;
    private final Instant createdAt = Instant.now();

    private final AtomicInteger completedCount = new AtomicInteger();
    private final AtomicInteger successCount = new AtomicInteger();
    private final AtomicInteger failedCount = new AtomicInteger();

    private volatile ProbeTaskStatus status = ProbeTaskStatus.PENDING;
    private volatile Instant startedAt;
    private volatile Instant finishedAt;

    public ProbeTask(String taskId, List<ProbeItem> probeItems) {
        this.taskId = taskId;
        this.probeItems = List.copyOf(probeItems);
    }

    /** 批次开始执行：PENDING -&gt; RUNNING（只允许一次）。 */
    public void markRunning() {
        if (status == ProbeTaskStatus.PENDING) {
            synchronized (this) {
                if (status == ProbeTaskStatus.PENDING) {
                    this.startedAt = Instant.now();
                    this.status = ProbeTaskStatus.RUNNING;
                }
            }
        }
    }

    /**
     * 任务级异常：任务无法正常完成（如存储、提交编排过程中出现非预期异常）。
     * 任意非终态状态可置为 FAILED，FAILED 为任务终态，不再变更。
     */
    public void markFailed() {
        synchronized (this) {
            if (status != ProbeTaskStatus.COMPLETED && status != ProbeTaskStatus.FAILED) {
                this.finishedAt = Instant.now();
                this.status = ProbeTaskStatus.FAILED;
            }
        }
    }

    /**
     * 记录一个 ProbeItem 进入终态（含 REJECTED）。
     * 全部 ProbeItem 终态后，批次置为 COMPLETED 并记录完成时间；FAILED 的任务不再变更状态。
     */
    public void recordCompletion(ProbeItemStatus terminalStatus) {
        completedCount.incrementAndGet();
        if (terminalStatus != ProbeItemStatus.SUCCESS) {
            failedCount.incrementAndGet();
        } else {
            successCount.incrementAndGet();
        }
        if (completedCount.get() == probeItems.size()) {
            synchronized (this) {
                if (status != ProbeTaskStatus.COMPLETED && status != ProbeTaskStatus.FAILED) {
                    this.finishedAt = Instant.now();
                    this.status = ProbeTaskStatus.COMPLETED;
                }
            }
        }
    }

    public String getTaskId() {
        return taskId;
    }

    public ProbeTaskStatus getStatus() {
        return status;
    }

    public List<ProbeItem> getProbeItems() {
        return Collections.unmodifiableList(probeItems);
    }

    public int getTotalCount() {
        return probeItems.size();
    }

    public int getCompletedCount() {
        return completedCount.get();
    }

    public int getSuccessCount() {
        return successCount.get();
    }

    public int getFailedCount() {
        return failedCount.get();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
