package com.syscloud.probe.probe.impl;

import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;
import com.syscloud.probe.domain.ProbeItemStatus;
import com.syscloud.probe.probe.TcpProbeClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;

/**
 * 原生 Socket TCP connect 探测实现（不使用第三方封装探测组件）。
 * <p>边界说明：timeout 仅约束 TCP 建连等待；域名解析可能发生在建连之前，
 * 不承诺 DNS 解析严格受该 timeout 限制。</p>
 */
@Component
public class TcpProbeClientImpl implements TcpProbeClient {

    private static final Logger log = LoggerFactory.getLogger(TcpProbeClientImpl.class);

    @Override
    public ProbeResult probe(ProbeTarget target) {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(target.host(), target.port()), (int) target.timeoutMs());
            return new ProbeResult(ProbeItemStatus.SUCCESS, elapsedMs(start), null, Instant.now());
        } catch (SocketTimeoutException e) {
            return classify(target, ProbeItemStatus.TIMEOUT, start,
                    "连接超时：" + target.timeoutMs() + "ms 内未完成建连");
        } catch (ConnectException e) {
            return classify(target, ProbeItemStatus.REFUSED, start, "连接被拒绝：" + e.getMessage());
        } catch (UnknownHostException e) {
            return classify(target, ProbeItemStatus.ERROR, start, "域名解析失败：" + target.host());
        } catch (IOException | IllegalArgumentException e) {
            return classify(target, ProbeItemStatus.ERROR, start,
                    e.getClass().getSimpleName() + "：" + e.getMessage());
        }
    }

    private ProbeResult classify(ProbeTarget target, ProbeItemStatus status, long startNanos, String message) {
        log.info("TCP探测完成: host={}, port={}, status={}, latencyMs={}, detail={}",
                target.host(), target.port(), status, elapsedMs(startNanos), message);
        return new ProbeResult(status, elapsedMs(startNanos), message, Instant.now());
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
