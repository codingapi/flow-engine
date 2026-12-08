package com.codingapi.flow.mock;

import com.codingapi.flow.exception.FlowNotFoundException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 失效 mockKey 必须显式失败（issue #338）。
 */
class MockInstanceFactoryTest {

    /**
     * 测试目标：不存在的 mockKey 不能静默回落真实仓储。
     * 前置条件：沙箱实例不存在（进程重启 / 已过期）。
     * 执行步骤：调用 getRequiredMockInstance。
     * 期望断言：抛出 mock.instance.notFound，报文包含失效 key。
     */
    @Test
    void shouldFailFastWhenMockInstanceMissing() {
        String missingKey = "missing-mock-" + System.nanoTime();

        FlowNotFoundException exception = assertThrows(FlowNotFoundException.class,
                () -> MockInstanceFactory.getInstance().getRequiredMockInstance(missingKey));

        assertTrue(exception.getErrCode().contains("mock.instance.notFound"));
        assertTrue(exception.getMessage().contains(missingKey));
    }
}