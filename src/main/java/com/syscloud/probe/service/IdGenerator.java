package com.syscloud.probe.service;

import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 任务 ID 生成器：UUID，全局唯一。
 */
@Component
public class IdGenerator {

    public String nextTaskId() {
        return UUID.randomUUID().toString();
    }
}
