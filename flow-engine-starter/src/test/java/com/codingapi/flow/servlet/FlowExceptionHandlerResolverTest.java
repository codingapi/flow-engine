package com.codingapi.flow.servlet;

import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowStateException;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.ModelAndView;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流程异常响应透传（issue #334 / #335）。
 */
class FlowExceptionHandlerResolverTest {

    private final FlowExceptionHandlerResolver resolver = new FlowExceptionHandlerResolver();

    /**
     * 测试目标：脚本正文缺失的 FlowStateException 必须返回专用 errCode 与可读 errMessage。
     * 前置条件：异常原样抛出或经 cause 链包装。
     * 执行步骤：交给解析器处理。
     * 期望断言：errCode、errMessage 均包含 key / slot 信息，不再落到 system.err。
     */
    @Test
    void shouldExposeFlowStateExceptionMessage() {
        FlowStateException exception = FlowStateException.scriptContentMissing(
                "missing-key", "NodeTitleStrategy#script");

        ModelAndView modelAndView = resolver.resolveException(null, null, null, exception);

        assertNotNull(modelAndView);
        assertEquals(false, modelAndView.getModel().get("success"));
        assertEquals("state.script.contentMissing", modelAndView.getModel().get("errCode"));
        String errMessage = String.valueOf(modelAndView.getModel().get("errMessage"));
        assertTrue(errMessage.contains("missing-key"));
        assertTrue(errMessage.contains("NodeTitleStrategy#script"));
    }

    /**
     * 测试目标：被其他异常包装的 FlowException 仍能透传。
     * 前置条件：RuntimeException#cause 为 FlowNotFoundException。
     * 执行步骤：交给解析器处理。
     * 期望断言：返回 cause 的 errCode / errMessage。
     */
    @Test
    void shouldUnwrapFlowExceptionFromCauseChain() {
        RuntimeException wrapper = new RuntimeException("transaction wrapper",
                FlowNotFoundException.workflow("not-exist"));

        ModelAndView modelAndView = resolver.resolveException(null, null, null, wrapper);

        assertNotNull(modelAndView);
        assertEquals("notFound.workflow.definition", modelAndView.getModel().get("errCode"));
        assertTrue(String.valueOf(modelAndView.getModel().get("errMessage")).contains("not-exist"));
    }

    /**
     * 测试目标：非流程异常不改变宿主既有处理行为。
     * 前置条件：普通 IllegalStateException。
     * 执行步骤：交给解析器处理。
     * 期望断言：返回 null，由后续解析器接管。
     */
    @Test
    void shouldIgnoreNonFlowException() {
        assertNull(resolver.resolveException(null, null, null, new IllegalStateException("boom")));
    }
}