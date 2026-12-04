package com.codingapi.flow.infra.groovy.register;

import com.codingapi.flow.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.gateway.IScriptGatewayProvider;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.InitializingBean;

/**
 * 把脚本 Gateway 装配进 framework 的静态上下文（与 GatewayContextRegister 同一模式）。
 */
@AllArgsConstructor
public class ScriptGatewayRegister implements InitializingBean {

    private final IScriptGatewayProvider provider;

    @Override
    public void afterPropertiesSet() {
        FlowScriptGatewayContext.getInstance().register(provider);
    }
}
