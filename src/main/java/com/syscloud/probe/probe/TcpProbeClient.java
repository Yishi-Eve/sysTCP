package com.syscloud.probe.probe;

import com.syscloud.probe.domain.ProbeResult;
import com.syscloud.probe.domain.ProbeTarget;

/**
 * TCP 探测客户端接口。
 * <p>定义成接口便于测试时注入替身（例如模拟 SocketTimeoutException），不依赖不稳定的公网网络。</p>
 */
public interface TcpProbeClient {

    /**
     * 对目标执行一次 TCP connect 探测，结果为 SUCCESS / TIMEOUT / REFUSED / ERROR 之一。
     */
    ProbeResult probe(ProbeTarget target);
}
