package com.codingapi.flow.properties;

import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityPolicy;
import com.codingapi.flow.register.OperatorIdentityPolicyRegister;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * starter 配置默认值与注册器测试（issue #297）。
 *
 * <p>starter 是业务接入的默认入口，默认不限制身份；框架自身的默认值仍是严格模式，
 * 两者通过 {@link OperatorIdentityPolicyRegister} 在启动时衔接。
 */
class FlowPropertiesTest {

    @AfterEach
    void tearDown() {
        OperatorIdentityPolicy.reset();
    }

    @Test
    void should_default_to_user_only_mode() {
        FlowProperties properties = new FlowProperties();
        assertEquals(OperatorIdentityMatchMode.USER_ONLY, properties.getIdentity().getMatchMode());
    }

    @Test
    void should_apply_configured_mode_to_framework() {
        FlowProperties properties = new FlowProperties();
        properties.getIdentity().setMatchMode(OperatorIdentityMatchMode.STRICT);

        new OperatorIdentityPolicyRegister(properties).afterPropertiesSet();

        assertEquals(OperatorIdentityMatchMode.STRICT, OperatorIdentityPolicy.matchMode());
    }
}
