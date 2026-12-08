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
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import com.codingapi.flow.session.FlowSession;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/**
 * 子流程结果确认脚本。
 */
@AllArgsConstructor
public class SubProcessResultScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.SUB_PROCESS_RESULT, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public SubProcessResultScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.SUB_PROCESS_RESULT, script, "SubProcessResultScript#script"));
    }

    public boolean execute(FlowSession session) {
        Object value = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.SUB_PROCESS_RESULT, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())),
                        new GroovyScriptRequest(session));
        return Boolean.TRUE.equals(value);
    }

    public static SubProcessResultScript defaultScript() {
        return new SubProcessResultScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.SUB_PROCESS_RESULT, ScriptRegistryContext.getInstance().getSubProcessResultScript(), "SubProcessResultScript#default"));
    }
}
