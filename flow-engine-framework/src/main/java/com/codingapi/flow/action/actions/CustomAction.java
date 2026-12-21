package com.codingapi.flow.action.actions;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;

import com.codingapi.flow.action.ActionDisplay;
import com.codingapi.flow.action.ActionType;
import com.codingapi.flow.action.BaseAction;
import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.manager.ActionManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.script.action.ActionCustomScript;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 自定义动作
 * <p>
 * 分为前端动作和后端动作两种，针对后端动作会执行 {@link CustomAction#script}的逻辑
 * 针对前端会在前端抛出 {@link CustomAction#triggerFrontEvent} 事件
 *
 */
public class CustomAction extends BaseAction {

    public static final String DEFAULT_TITLE = "自定义";

    /**
     * 后端处理脚本
     */
    private ActionCustomScript script;

    /**
     * 前端执行动作
     */
    private String triggerFrontEvent;


    public static CustomAction defaultAction() {
        CustomAction action = new CustomAction();
        action.setId(FlowIDGeneratorGatewayContext.getInstance().generateActionId());
        action.setTitle(DEFAULT_TITLE);
        action.setEnable(true);
        action.setType(ActionType.CUSTOM.name());
        action.setDisplay(ActionDisplay.defaultDisplay(DEFAULT_TITLE));
        action.script = ActionCustomScript.defaultScript();
        return action;
    }


    /**
     * 静态解析脚本返回的目标动作类型（不执行自定义脚本）。
     *
     * <p>前端事件动作、缺少脚本或动态脚本（无法静态判定）返回 {@code null}；
     * 只读预检据此返回明确的「无法判定」信号，避免误判为空需求。
     *
     * @return 目标动作类型；无法静态判定时返回 {@code null}
     */
    public String resolveStaticTriggerType() {
        if (StringUtils.hasText(triggerFrontEvent)) {
            return null;
        }
        return script == null ? null : script.resolveStaticTriggerType();
    }

    @Override
    public void run(FlowSession flowSession) {
        if (StringUtils.hasText(triggerFrontEvent)) {
            throw new FlowExecutionException("custom.action", "前端脚本后端无法执行");
        }
        IRepositoryHolder repositoryHolder = flowSession.getRepositoryHolder();
        String actionType = script.execute(flowSession);
        IFlowNode currentNode = flowSession.getCurrentNode();
        ActionManager actionManager = currentNode.actionManager();

        IFlowAction nextAction = actionManager.getActionByType(actionType);

        if (nextAction == null) {
            throw FlowExecutionException.customActionNextNotFound();
        }

        FlowSession triggerSession = flowSession.updateSession(nextAction);
        repositoryHolder.createFlowActionService(triggerSession).action();
    }

    @Override
    public void copy(IFlowAction action) {
        super.copy(action);
        this.script = ((CustomAction) action).script;
    }

    public void setScriptRef(FlowScriptRef ref) {
        this.script = ref == null ? null : new ActionCustomScript(ref);
    }

    public static CustomAction fromMap(Map<String, Object> data) {
        CustomAction action = BaseAction.fromMap(data, CustomAction.class);
        Object script = data.get("script");
        action.setScriptRef(FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.ACTION_CUSTOM, script, "CustomAction#script"));
        action.triggerFrontEvent = (String) data.get("triggerFrontEvent");

        return action;
    }


    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> data = super.toMap();
        if (script != null) {
            data.put("script", FlowScriptJsonContext.getInstance().toJsonValue(script.getScript(), "CustomAction#script"));
            data.put("triggerType", script.getTriggerType());
        }
        if (triggerFrontEvent != null) {
            data.put("triggerFrontEvent", triggerFrontEvent);
        }
        return data;
    }
}
