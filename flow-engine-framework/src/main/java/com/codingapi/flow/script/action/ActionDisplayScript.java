package com.codingapi.flow.script.action;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import java.util.Map;

import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
public class ActionDisplayScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.ACTION_DISPLAY, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public ActionDisplayScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.ACTION_DISPLAY, script, "ActionDisplayScript#script"));
    }

    /**
     * 返回的动作类型的type
     */
    public boolean execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        return FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ACTION_DISPLAY, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    /**
     * 默认节点脚本
     */
    public static ActionDisplayScript defaultScript() {
        return new ActionDisplayScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.ACTION_DISPLAY, ScriptRegistryContext.getInstance().getActionDisplayScript(), "ActionDisplayScript#default"));
    }
}
