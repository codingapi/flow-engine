package com.codingapi.flow.script.registry;

import com.codingapi.flow.script.ScriptDefaultConstants;

/**
 * 默认脚本注册实现。
 * <p>
 * 返回的是<b>脚本正文</b>（不是 key）：REF 模式下新脚本在保存流程定义时才生成 key，
 * 设计器新建节点/分支时只携带正文，避免为默认脚本预先写库。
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
    public String getActionRejectScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_REJECT;
    }

    @Override
    public String getActionDisplayScript() {
        return ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_DISPLAY;
    }
}
