package com.codingapi.flow.script.registry;

import com.codingapi.flow.script.ScriptDefaultConstants;

/**
 * 默认脚本注册实现。
 * <p>
 * 直接返回脚本正文作为引用——framework 不生成、不解释脚本 key。
 * 由 {@code IScriptExecutor} 实现决定如何解析：key 模式把正文视作内联脚本直接编译，
 * 正文模式原样使用。
 */
public class DefaultScriptRegistry implements IScriptRegistry {

    @Override
    public String getRouterScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ROUTER;
    }

    @Override
    public String getNodeTitleScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_NODE_TITLE;
    }

    @Override
    public String getConditionScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_CONDITION;
    }

    @Override
    public String getTriggerScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_TRIGGER;
    }

    @Override
    public String getSubProcessScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_SUB_PROCESS;
    }

    @Override
    public String getSubProcessResultScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_SUB_PROCESS_RESULT;
    }

    @Override
    public String getOperatorLoadScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_OPERATOR_LOAD;
    }

    @Override
    public String getOperatorMatchScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_OPERATOR_MATCH;
    }

    @Override
    public String getErrorTriggerScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ERROR_TRIGGER;
    }

    @Override
    public String getActionCustomScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_CUSTOM;
    }

    @Override
    public String getActionDisplayScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_DISPLAY;
    }

    @Override
    public String getActionRejectScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_REJECT;
    }
}
