package com.codingapi.flow.infra.groovy.register;

import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.InitializingBean;

/**
 * 把脚本执行端口注册到 framework 的运行时上下文（issue #316）。
 * <p>
 * 与 {@code GatewayContextRegister} 使用同一种注册方式：构造注入依赖，
 * 由 Spring 在 Bean 初始化阶段完成静态上下文的装配。
 */
@AllArgsConstructor
public class ScriptExecutorRegister implements InitializingBean {

    private final IScriptExecutor scriptExecutor;

    @Override
    public void afterPropertiesSet() {
        FlowScriptRuntimeContext.getInstance().setScriptExecutor(scriptExecutor);
    }
}
