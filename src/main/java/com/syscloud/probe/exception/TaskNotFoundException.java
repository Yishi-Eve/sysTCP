package com.syscloud.probe.exception;

/**
 * 查询的 taskId 不存在。
 */
public class TaskNotFoundException extends RuntimeException {

    public TaskNotFoundException(String taskId) {
        super("任务不存在: " + taskId);
    }
}
