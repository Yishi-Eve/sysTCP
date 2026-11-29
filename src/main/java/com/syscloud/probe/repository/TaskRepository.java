package com.syscloud.probe.repository;

import com.syscloud.probe.domain.BatchTask;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存任务存储。
 * <p>已知限制：单实例内存存储，应用重启后任务数据丢失；长运行需增加保留时长/定时清理。</p>
 */
@Repository
public class TaskRepository {

    private final Map<String, BatchTask> tasks = new ConcurrentHashMap<>();

    public BatchTask save(BatchTask task) {
        tasks.put(task.getTaskId(), task);
        return task;
    }

    public Optional<BatchTask> findById(String taskId) {
        return Optional.ofNullable(tasks.get(taskId));
    }
}
