package com.syscloud.probe.domain;

/**
 * 单个探测目标（不可变值对象）。
 *
 * @param host      目标主机（IP 或域名）
 * @param port      目标端口
 * @param timeoutMs 连接超时时间（毫秒）
 */
public record ProbeTarget(String host, int port, long timeoutMs) {
}
