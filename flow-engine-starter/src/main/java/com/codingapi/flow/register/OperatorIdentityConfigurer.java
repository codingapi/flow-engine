package com.codingapi.flow.register;

import com.codingapi.flow.operator.OperatorIdentityContext;
import com.codingapi.flow.properties.FlowProperties;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.InitializingBean;

/**
 * 把 Spring 配置里的身份匹配模式写入框架层（issue #297 / #311 P3）。
 *
 * <p>framework 不依赖 Spring，模式只能通过 {@link OperatorIdentityContext} 这个单例传递；
 * 本配置器在容器启动时完成写入，与 {@link GatewayContextRegister} 的初始化方式保持一致。
 *
 * <p>命名从 {@code Register} 改为 {@code Configurer}：它做的事情是「把配置写进上下文」，
 * 不是注册 Bean。
 */
@AllArgsConstructor
public class OperatorIdentityConfigurer implements InitializingBean {

    private final FlowProperties flowProperties;

    @Override
    public void afterPropertiesSet() {
        OperatorIdentityContext.getInstance().use(flowProperties.getIdentity().getMatchMode());
    }
}
