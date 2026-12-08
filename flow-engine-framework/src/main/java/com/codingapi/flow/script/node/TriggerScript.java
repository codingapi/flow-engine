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

/**
 * 触发节点脚本
 */
@AllArgsConstructor
public class TriggerScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.TRIGGER, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public TriggerScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.TRIGGER, script, "TriggerScript#script"));
    }

    public void execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.TRIGGER, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    public static TriggerScript defaultScript() {
        return new TriggerScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.TRIGGER, ScriptRegistryContext.getInstance().getTriggerScript(), "TriggerScript#default"));
    }
}
