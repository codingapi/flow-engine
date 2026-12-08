package com.codingapi.flow.script.factory;

import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.ref.FlowScriptRef;

/**
 * 脚本创建兼容入口：直接写入 t_script_key 并返回 key。
 * <p>
 * 新代码应使用 {@link FlowScriptTypes} 与 {@code FlowScriptRef}（REF 模式），在保存流程定义时
 * 由 {@code GroovyScriptBatchStore} 统一落库。本类仅保留给既有调用方/测试构造脚本 key。
 */
public class FlowGroovyScriptFactory {

    public static FlowScriptKey createRouterScript(String script) {
        return create(FlowScriptTypes.ROUTER, script);
    }

    public static FlowScriptKey createNodeTitleScript(String script) {
        return create(FlowScriptTypes.NODE_TITLE, script);
    }

    public static FlowScriptKey createConditionScript(String script) {
        return create(FlowScriptTypes.CONDITION, script);
    }

    public static FlowScriptKey createTriggerScript(String script) {
        return create(FlowScriptTypes.TRIGGER, script);
    }

    public static FlowScriptKey createSubProcessScript(String script) {
        return create(FlowScriptTypes.SUB_PROCESS, script);
    }

    public static FlowScriptKey createSubProcessResultScript(String script) {
        return create(FlowScriptTypes.SUB_PROCESS_RESULT, script);
    }

    public static FlowScriptKey createOperatorLoadScript(String script) {
        return create(FlowScriptTypes.OPERATOR_LOAD, script);
    }

    public static FlowScriptKey createOperatorMatchScript(String script) {
        return create(FlowScriptTypes.OPERATOR_MATCH, script);
    }

    public static FlowScriptKey createErrorTriggerScript(String script) {
        return create(FlowScriptTypes.ERROR_TRIGGER, script);
    }

    public static FlowScriptKey createActionDisplayScript(String script) {
        return create(FlowScriptTypes.ACTION_DISPLAY, script);
    }

    public static FlowScriptKey createActionCustomScript(String script) {
        return create(FlowScriptTypes.ACTION_CUSTOM, script);
    }

    public static FlowScriptKey createActionRejectScript(String script) {
        return create(FlowScriptTypes.ACTION_REJECT, script);
    }

    private static FlowScriptKey create(String metaType, String script) {
        FlowScriptRef saved = FlowScriptGatewayContext.getInstance().repository()
                .save(metaType, FlowScriptRef.of(script));
        return new FlowScriptKey(saved.key(), script);
    }

    /**
     * 已持久化脚本的 key + 正文。
     */
    public static final class FlowScriptKey {

        private final String key;

        private final String script;

        private FlowScriptKey(String key, String script) {
            this.key = key;
            this.script = script;
        }

        public String getKey() {
            return key;
        }

        public String getScript() {
            return script;
        }
    }
}
