package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.action.actions.service.ActionConfirmation;
import com.codingapi.flow.action.actions.service.PassActionConfirmationResolver;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.pojo.request.FlowActionPrecheckItem;
import com.codingapi.flow.pojo.request.FlowActionPrecheckRequest;
import com.codingapi.flow.pojo.response.FlowActionPrecheckResult;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.FlowSessionVerifyScope;
import com.codingapi.flow.session.IRepositoryHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * 流程动作只读预检服务。
 *
 * <p>职责：在真正提交前回答「这一批待办按本次意见提交时，第一步是否还需要人工选择
 * 下级分支，以及下游还需要为哪些 APPROVER_SELECT 节点设定审批人」。与
 * {@link PassAction} 共用 {@link ManualNodeSelectResolver}、
 * {@link ApproverSelectNodeCollector} 作为需求收集的唯一真源，并通过
 * {@link FlowActionSessionLoader} 与正式办理共用同一套会话装载与校验流程，
 * 预检结果与实际提交响应口径一致。
 *
 * <p>本服务严格只读：不落库、不推进流程、不产生事件，也不修改记录与分配关系。
 */
public class FlowActionPrecheckService {

    private final FlowActionPrecheckRequest request;
    private final FlowActionSessionLoader sessionLoader;

    public FlowActionPrecheckService(FlowActionPrecheckRequest request, IRepositoryHolder repositoryHolder) {
        this.request = request;
        this.sessionLoader = new FlowActionSessionLoader(repositoryHolder);
    }

    public List<FlowActionPrecheckResult> precheck() {
        request.verify();
        List<FlowActionPrecheckResult> results = new ArrayList<>();
        for (FlowActionPrecheckItem item : request.getRecords()) {
            results.add(precheckItem(item));
        }
        return results;
    }

    private FlowActionPrecheckResult precheckItem(FlowActionPrecheckItem item) {
        FlowActionSessionContext context = sessionLoader.load(
                item.getRecordId(), item.getFormData(), item.getAdvice());
        IFlowAction flowAction = context.getFlowAction();

        // 通过动作：按预检校验口径（跳过意见/签名必填，保留业务表单等校验）校验，
        // 并通过与 PassAction 共用的确认需求判定器输出结果
        if (flowAction instanceof PassAction) {
            context.verifySession(FlowSessionVerifyScope.PRECHECK);
            ActionConfirmation confirmation = new PassActionConfirmationResolver(
                    context.getFlowSession()).resolve();
            return toResult(item.getRecordId(), confirmation);
        }

        // 自定义动作：不执行脚本，仅静态解析其委派的目标动作
        if (flowAction instanceof CustomAction customAction) {
            String triggerType = customAction.resolveStaticTriggerType();
            if (triggerType == null) {
                // 动态脚本无法静态判定：返回明确信号，不能当作空需求
                return FlowActionPrecheckResult.undetermined(item.getRecordId());
            }
            IFlowAction targetAction = context.getFlowSession().getCurrentNode()
                    .actionManager().getActionByType(triggerType);
            if (targetAction == null) {
                throw FlowExecutionException.customActionNextNotFound();
            }
            if (!(targetAction instanceof PassAction)) {
                context.verifySession(FlowSessionVerifyScope.PRECHECK);
                return new FlowActionPrecheckResult(item.getRecordId(), new ArrayList<>());
            }
            // 自定义 PASS：与正式执行语义一致，按目标 PassAction 的业务校验口径预检，
            // 并使用目标动作会话（currentAction=PassAction）计算确认需求
            context.verifySession(FlowSessionVerifyScope.PRECHECK, targetAction);
            FlowSession effectiveSession = context.getFlowSession().updateSession(targetAction);
            ActionConfirmation confirmation = new PassActionConfirmationResolver(effectiveSession).resolve();
            return toResult(item.getRecordId(), confirmation);
        }

        // 其他动作（非通过）：保持既有校验口径，不产生选人/分支需求
        context.verifySession(FlowSessionVerifyScope.PRECHECK);
        return new FlowActionPrecheckResult(item.getRecordId(), new ArrayList<>());
    }

    private FlowActionPrecheckResult toResult(long recordId, ActionConfirmation confirmation) {
        if (confirmation.isManualNodeSelectRequired()) {
            return new FlowActionPrecheckResult(recordId, true, confirmation.getManualNodeOptions(), List.of());
        }
        return new FlowActionPrecheckResult(recordId, confirmation.getOperatorSelectOptions());
    }
}
