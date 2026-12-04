package com.codingapi.flow.script.action;

import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.script.utils.GroovyScriptUtils;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/**
 * 自定义脚本
 */
@AllArgsConstructor
public class ActionCustomScript {

    @Getter
    @FlowScriptRef
    private final String script;


    /**
     * 获取触发类型
     */
    public String getTriggerType(){
        if(script!=null){
            String scriptData = FlowScriptRuntimeContext.getInstance().getScript(script);

            String returnData = GroovyScriptUtils.getReturnScript(scriptData);
            if(returnData != null && !returnData.isBlank()){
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
                .execute(script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    /**
     * 默认节点脚本
     */
    public static ActionCustomScript defaultScript() {
        return new ActionCustomScript(ScriptRegistryContext.getInstance().getActionCustomScript());
    }

}
