package com.codingapi.flow.script.node;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyWorkflowRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/**
 * 人员匹配脚本
 */
@AllArgsConstructor
public class OperatorMatchScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.OPERATOR_MATCH, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public OperatorMatchScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.OPERATOR_MATCH, script, "OperatorMatchScript#script"));
    }

    public boolean execute(GroovyWorkflowRequest request) {
        return FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.OPERATOR_MATCH, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    /**
     * 任意人
     */
    public static OperatorMatchScript any() {
        return new OperatorMatchScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.OPERATOR_MATCH, ScriptRegistryContext.getInstance().getOperatorMatchScript(), "OperatorMatchScript#default"));
    }
}
