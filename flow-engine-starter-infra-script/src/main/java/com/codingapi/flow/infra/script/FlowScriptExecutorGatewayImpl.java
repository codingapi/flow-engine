package com.codingapi.flow.infra.script;

import com.codingapi.flow.script.gateway.FlowScriptExecutorGateway;
import com.codingapi.script.executor.ScriptExecutor;

import java.util.Map;

/**
 * 脚本执行 Gateway 的生产实现：委托 springboot-script 的 ScriptExecutor。
 */
public class FlowScriptExecutorGatewayImpl implements FlowScriptExecutorGateway {

    private final ScriptExecutor executor;

    public FlowScriptExecutorGatewayImpl(ScriptExecutor executor) {
        this.executor = executor;
    }

    @Override
    public <T> T invoke(String metaType, String content, Map<String, Object> binds, Object... args) {
        return executor.invoke(metaType, content, binds, args);
    }
}
