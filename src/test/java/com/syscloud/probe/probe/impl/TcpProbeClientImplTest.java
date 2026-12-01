package com.syscloud.probe.probe.impl;

import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;
import com.syscloud.probe.domain.ProbeItemStatus;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TCP 探测组件测试（对应 TC-01/TC-02/异常分类）。
 * <p>超时场景按计划书 6.3 节用测试替身在 Service 层模拟，避免依赖不稳定的公网网络。</p>
 */
class TcpProbeClientImplTest {

    private final TcpProbeClientImpl client = new TcpProbeClientImpl();

    @Test
    void openPortShouldReturnSuccess() throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            ProbeResult result = client.probe(
                    new ProbeTarget("127.0.0.1", serverSocket.getLocalPort(), 3000));

            assertThat(result.status()).isEqualTo(ProbeItemStatus.SUCCESS);
            assertThat(result.latencyMs()).isGreaterThanOrEqualTo(0);
            assertThat(result.errorMessage()).isNull();
        }
    }

    @Test
    void closedPortShouldReturnRefused() throws IOException {
        int freePort;
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            freePort = serverSocket.getLocalPort(); // 取一个确定空闲的端口后立即释放
        }
        ProbeResult result = client.probe(new ProbeTarget("127.0.0.1", freePort, 3000));

        assertThat(result.status()).isEqualTo(ProbeItemStatus.REFUSED);
        assertThat(result.errorMessage()).isNotNull();
    }

    @Test
    void unknownHostShouldReturnError() {
        // .invalid 是 RFC 2606 保留的永不可解析顶级域，保证域名解析失败
        ProbeResult result = client.probe(new ProbeTarget("no-such-host.invalid", 80, 1000));

        assertThat(result.status()).isEqualTo(ProbeItemStatus.ERROR);
        assertThat(result.errorMessage()).contains("域名解析失败");
    }
}
