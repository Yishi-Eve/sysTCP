package com.syscloud.probe.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 批次任务聚合模型：一个 taskId 对应一批探测目标。
 * <p>批次状态由子任务终态计数驱动：全部子任务进入终态后批次置为 COMPLETED。</p>
 */
public class BatchTask {

    private final String taskId;
    private final List<SubTask> subTasks;
    private final Instant createdAt = Instant.now();

    private final AtomicInteger completedCount = new AtomicInteger();
    private final AtomicInteger successCount = new AtomicInteger();
    private final AtomicInteger failedCount = new AtomicInteger();

    private volatile BatchStatus status = BatchStatus.PENDING;
    private volatile Instant startedAt;
    private volatile Instant finishedAt;

    public BatchTask(String taskId, List<SubTask> subTasks) {
        this.taskId = taskId;
        this.subTasks = List.copyOf(subTasks);
    }

    /** 批次开始执行：PENDING -> RUNNING（只允许一次）。 */
    public void markRunning() {
        if (status == BatchStatus.PENDING) {
            synchronized (this) {
                if (status == BatchStatus.PENDING) {
                    this.startedAt = Instant.now();
                    this.status = BatchStatus.RUNNING;
                }
            }
        }
    }

    /**
     * 记录一个子任务进入终态（含 REJECTED）。
     * 全部子任务终态后，批次置为 COMPLETED 并记录完成时间。
     */
    public void recordCompletion(SubTaskStatus terminalStatus) {
        completedCount.incrementAndGet();
        if (terminalStatus != SubTaskStatus.SUCCESS) {
            failedCount.incrementAndGet();
        } else {
            successCount.incrementAndGet();
        }
        if (completedCount.get() == subTasks.size()) {
            synchronized (this) {
                if (status != BatchStatus.COMPLETED) {
                    this.finishedAt = Instant.now();
                    this.status = BatchStatus.COMPLETED;
                }
            }
        }
    }

    public String getTaskId() {
        return taskId;
    }

    public BatchStatus getStatus() {
        return status;
    }

    public List<SubTask> getSubTasks() {
        return Collections.unmodifiableList(subTasks);
    }

    public int getTotalCount() {
        return subTasks.size();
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
