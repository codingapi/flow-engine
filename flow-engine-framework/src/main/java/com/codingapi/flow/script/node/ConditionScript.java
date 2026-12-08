package com.codingapi.flow.script.node;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

@AllArgsConstructor
public class ConditionScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.CONDITION, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public ConditionScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.CONDITION, script, "ConditionScript#script"));
    }

    public boolean execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        return FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.CONDITION, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    public static ConditionScript defaultScript() {
        return new ConditionScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.CONDITION, ScriptRegistryContext.getInstance().getConditionScript(), "ConditionScript#default"));
    }
}
