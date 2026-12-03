package com.codingapi.flow.operator;

import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 身份标识归一化规则测试。
 *
 * <p>约定的核心规则：null 与空串等价，统一视为「默认身份」（issue #288）。
 */
class OperatorIdentityTest {

    @Test
    void should_normalize_null_to_empty() {
        // given
        String identity = null;

        // when
        String normalized = OperatorIdentity.of(identity).value();

        // then
        assertEquals("", normalized);
    }

    @Test
    void should_keep_identity_value() {
        // given
        String identity = "department1";

        // when
        String normalized = OperatorIdentity.of(identity).value();

        // then
        assertEquals("department1", normalized);
    }

    @Test
    void should_treat_null_and_empty_as_default() {
        assertTrue(OperatorIdentity.of((String) null).isDefault());
        assertTrue(OperatorIdentity.of("").isDefault());
        assertFalse(OperatorIdentity.of("department1").isDefault());
    }

    @Test
    void should_compare_identities_null_safe() {
        assertTrue(OperatorIdentity.of((String) null).same(OperatorIdentity.of("")));
        assertTrue(OperatorIdentity.of("department1").same(OperatorIdentity.of("department1")));
        assertFalse(OperatorIdentity.of("department1").same(OperatorIdentity.of("department2")));
        assertFalse(OperatorIdentity.of((String) null).same(OperatorIdentity.of("department1")));
    }

    @Test
    void should_read_identity_from_operator_and_handle_null_operator() {
        // given
        IFlowOperator operator = new User(1, "张三");

        // when & then
        assertEquals("", OperatorIdentity.of(operator).value());
        assertEquals("", OperatorIdentity.of((String) null).value());
    }

    @Test
    void should_provide_default_identity_on_operator_interface() {
        // given：未实现身份的存量操作者（测试 User 未覆盖 default 方法）
        IFlowOperator operator = new IFlowOperator() {
            @Override
            public long getUserId() {
                return 1;
            }

            @Override
            public String getName() {
                return "张三";
            }

            @Override
            public boolean isFlowManager() {
                return false;
            }

            @Override
            public IFlowOperator forwardOperator(GroovyScriptRequest request) {
                return null;
            }
        };

        // when & then：默认身份为空串，附加属性为空集合，保证存量实现零改动可用
        assertEquals("", operator.getIdentity());
    }

    @Test
    void should_allow_downstream_override_identity() {
        // given
        IFlowOperator operator = new IdentityUser(1, "张三", "department1");

        // when & then
        assertEquals("department1", OperatorIdentity.of(operator).value());
    }

    /**
     * 模拟下游自定义身份的操作者实现。
     */
    private static class IdentityUser extends User {

        private final String identity;

        IdentityUser(long userId, String name, String identity) {
            super(userId, name);
            this.identity = identity;
        }

        @Override
        public String getIdentity() {
            return identity;
        }

    }
}
