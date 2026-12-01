package com.syscloud.probe.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ProbeItem 状态流转单元测试：
 * PENDING -> RUNNING -> 终态，或 PENDING 直达终态（如 REJECTED）；终态只允许进入一次。
 */
class ProbeItemTest {

    private ProbeItem newItem() {
        return new ProbeItem(new ProbeTarget("127.0.0.1", 9001, 3000));
    }

    @Test
    void markRunningShouldTransitionPendingToRunningOnce() {
        ProbeItem item = newItem();
        assertThat(item.getStatus()).isEqualTo(ProbeItemStatus.PENDING);

        item.markRunning();
        assertThat(item.getStatus()).isEqualTo(ProbeItemStatus.RUNNING);

        item.markRunning(); // 重复调用无效
        assertThat(item.getStatus()).isEqualTo(ProbeItemStatus.RUNNING);
    }

    @Test
    void completeShouldBeAllowedFromPendingAndRunningButOnlyOnce() {
        // PENDING 直达终态（如被线程池拒绝）
        ProbeItem rejected = newItem();
        assertThat(rejected.complete(ProbeItemStatus.REJECTED,
                new ProbeResult(ProbeItemStatus.REJECTED, 0L, "rejected", Instant.now()))).isTrue();
        assertThat(rejected.getStatus()).isEqualTo(ProbeItemStatus.REJECTED);
        // 终态后不可再次流转
        assertThat(rejected.complete(ProbeItemStatus.SUCCESS,
                new ProbeResult(ProbeItemStatus.SUCCESS, 1L, null, Instant.now()))).isFalse();
        assertThat(rejected.getStatus()).isEqualTo(ProbeItemStatus.REJECTED);

        // RUNNING -> 终态
        ProbeItem item = newItem();
        item.markRunning();
        assertThat(item.complete(ProbeItemStatus.SUCCESS,
                new ProbeResult(ProbeItemStatus.SUCCESS, 1L, null, Instant.now()))).isTrue();
        assertThat(item.getStatus()).isEqualTo(ProbeItemStatus.SUCCESS);
    }

    @Test
    void terminalCheckShouldTreatRunningAsNonTerminal() {
        assertThat(ProbeItem.isTerminal(ProbeItemStatus.PENDING)).isFalse();
        assertThat(ProbeItem.isTerminal(ProbeItemStatus.RUNNING)).isFalse();
        for (ProbeItemStatus s : ProbeItemStatus.values()) {
            if (s != ProbeItemStatus.PENDING && s != ProbeItemStatus.RUNNING) {
                assertThat(ProbeItem.isTerminal(s)).as(s.name()).isTrue();
            }
        }
    }
}
