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
 * 节点待办标题脚本
 */
@AllArgsConstructor
public class NodeTitleScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.NODE_TITLE, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public NodeTitleScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.NODE_TITLE, script, "NodeTitleScript#script"));
    }


    public String execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        return FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.NODE_TITLE, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    /**
     * 默认脚本
     */
    public static NodeTitleScript defaultScript() {
        return new NodeTitleScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.NODE_TITLE, ScriptRegistryContext.getInstance().getNodeTitleScript(), "NodeTitleScript#default"));
    }
}
