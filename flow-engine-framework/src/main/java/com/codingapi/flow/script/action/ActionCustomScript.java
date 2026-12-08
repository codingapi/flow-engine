package com.codingapi.flow.script.action;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.script.utils.GroovyScriptUtils;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 自定义脚本
 */
@AllArgsConstructor
public class ActionCustomScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.ACTION_CUSTOM, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public ActionCustomScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.ACTION_CUSTOM, script, "ActionCustomScript#script"));
    }


    /**
     * 获取触发类型
     */
    public String getTriggerType(){
        if(script!=null){
            String scriptData = script.content();
            if(!StringUtils.hasText(scriptData) && script.key() != null){
                scriptData = FlowScriptJsonContext.getInstance()
                        .resolveContent(script.key(), "ActionCustomScript#script");
            }
            if(!StringUtils.hasText(scriptData)){
                return null;
            }

            String returnData = GroovyScriptUtils.getReturnScript(scriptData);
            if(StringUtils.hasText(returnData)){
                return returnData.replace("\"","").replace("'","");
            }
        }
        return null;
    }

    /**
     * 返回的动作类型的type
     */
    public String execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        return FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ACTION_CUSTOM, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    /**
     * 默认节点脚本
     */
    public static ActionCustomScript defaultScript() {
        return new ActionCustomScript(FlowScriptJsonContext.getInstance().fromJson(FlowScriptTypes.ACTION_CUSTOM, ScriptRegistryContext.getInstance().getActionCustomScript(), "ActionCustomScript#default"));
    }

}
