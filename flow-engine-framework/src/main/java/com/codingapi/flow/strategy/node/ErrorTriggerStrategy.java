package com.codingapi.flow.strategy.node;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;

import com.codingapi.flow.common.IMapConvertor;
import com.codingapi.flow.error.ErrorThrow;
import com.codingapi.flow.script.node.ErrorTriggerScript;
import com.codingapi.flow.session.FlowSession;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 错误触发策略配置(没有匹配到人时)
 */
@NoArgsConstructor
public class ErrorTriggerStrategy extends BaseStrategy {

    private ErrorTriggerScript errorTriggerScript;

    public ErrorTriggerStrategy(String script) {
        this.errorTriggerScript = new ErrorTriggerScript(script);
    }

    @Override
    public void copy(INodeStrategy target) {
        this.errorTriggerScript = ((ErrorTriggerStrategy) target).errorTriggerScript;
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = super.toMap();
        map.put("script", FlowScriptJsonContext.getInstance().toJsonValue(
                errorTriggerScript.getScript(), "ErrorTriggerStrategy#script"));
        return map;
    }

    public static ErrorTriggerStrategy fromMap(Map<String, Object> map) {
        ErrorTriggerStrategy strategy = IMapConvertor.fromMap(map, ErrorTriggerStrategy.class);
        if (strategy == null) return null;
        strategy.errorTriggerScript = new ErrorTriggerScript(FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.ERROR_TRIGGER, map.get("script"), "ErrorTriggerStrategy#script"));
        return strategy;
    }

    public ErrorThrow errorTrigger(FlowSession flowSession) {
        return errorTriggerScript.execute(flowSession);
    }


    public static ErrorTriggerStrategy defaultStrategy() {
        ErrorTriggerStrategy strategy = new ErrorTriggerStrategy();
        strategy.errorTriggerScript = ErrorTriggerScript.defaultScript();
        return strategy;
    }

}
