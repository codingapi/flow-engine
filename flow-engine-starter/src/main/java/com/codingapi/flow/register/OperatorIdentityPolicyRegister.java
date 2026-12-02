package com.codingapi.flow.register;

import com.codingapi.flow.operator.OperatorIdentityPolicy;
import com.codingapi.flow.properties.FlowProperties;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.InitializingBean;

/**
 * 把 Spring 配置里的身份匹配模式写入框架层（issue #297）。
 *
 * <p>framework 不依赖 Spring，模式只能通过 {@link OperatorIdentityPolicy} 的静态持有者传递；
 * 本注册器在容器启动时完成注入，与 {@link GatewayContextRegister} 的初始化方式保持一致。
 */
@AllArgsConstructor
public class OperatorIdentityPolicyRegister implements InitializingBean {

    private final FlowProperties flowProperties;

    @Override
    public void afterPropertiesSet() {
        OperatorIdentityPolicy.setMatchMode(flowProperties.getIdentity().getMatchMode());
    }
}
