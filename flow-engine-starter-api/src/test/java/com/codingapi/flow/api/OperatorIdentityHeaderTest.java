package com.codingapi.flow.api;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.operator.OperatorIdentity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 身份取值优先级测试（issue #301）。
 *
 * <p>背景：身份原先只从 query 参数读取，而引擎查询接口用 {@code SearchRequest} 接收请求，
 * 会把 query 参数当成实体过滤字段，导致
 * {@code Field operatorIdentity not found in class hierarchy}。
 * 改为请求头优先，同时保留 query 兼容。
 */
class OperatorIdentityHeaderTest {

    @Test
    void should_prefer_header_over_parameter() {
        // given：请求头与 query 同时携带，且取值不同
        String header = "department1";
        String parameter = "department2";

        // when
        String raw = OperatorIdentityHeader.resolve(header, parameter, true);

        // then：请求头优先
        assertEquals("department1", OperatorIdentity.of(raw).validate().value());
    }

    @Test
    void should_fallback_to_parameter_when_header_absent() {
        // given：仅 query 携带（旧前端 / curl 直连）
        // when
        String raw = OperatorIdentityHeader.resolve(null, "department1", true);

        // then
        assertEquals("department1", OperatorIdentity.of(raw).validate().value());
    }

    @Test
    void should_return_null_when_neither_present() {
        // given / when：两者都未携带，交由调用方回退到登录用户身份
        String raw = OperatorIdentityHeader.resolve(null, null, false);

        // then
        assertNull(raw);
    }

    @Test
    void should_treat_empty_header_as_default_identity() {
        // given：显式选择「默认身份」时请求头为空串，需要与「未携带」区分
        // when
        String raw = OperatorIdentityHeader.resolve("", "department1", true);

        // then：空串表示默认身份，不能回退到 query
        assertEquals(OperatorIdentity.DEFAULT.value(), OperatorIdentity.of(raw).validate().value());
    }

    @Test
    void should_reject_invalid_identity_from_header() {
        // given：请求头携带非法身份（包含合并键分隔符）
        // when / then：入口即拒绝，避免污染落库与缓存键
        String raw = OperatorIdentityHeader.resolve("department#1", null, false);
        assertThrows(FlowValidationException.class, () -> OperatorIdentity.of(raw).validate().value());
    }
}
