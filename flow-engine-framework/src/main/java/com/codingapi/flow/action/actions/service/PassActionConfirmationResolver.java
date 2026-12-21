package com.codingapi.flow.action.actions.service;

import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.pojo.response.NodeOption;
import com.codingapi.flow.session.FlowSession;

import java.util.ArrayList;
import java.util.List;

/**
 * 「通过」动作确认需求判定器。
 *
 * <p>唯一真源：{@code PassAction} 实际提交与只读预检共用本判定器，统一计算本次提交
 * 是否需要先人工选择下级分支、或为哪些下游节点设定操作人。
 */
public class PassActionConfirmationResolver {

    private final FlowSession flowSession;

    public PassActionConfirmationResolver(FlowSession flowSession) {
        this.flowSession = flowSession;
    }

    /**
     * 计算本次提交的确认需求。
     *
     * @return 确认需求（人工分支优先于下游选人）
     */
    public ActionConfirmation resolve() {
        List<IFlowNode> nextNodes = flowSession.matchNextNodes();

        // 与 PassAction 一致：唯一直接下游为人工节点且本次未指定分支时，第一步需要人工选择分支，
        // 不再继续收集各分支内的审批人设定节点
        List<NodeOption> manualNodeOptions = new ManualNodeSelectResolver(flowSession).resolve(nextNodes);
        if (manualNodeOptions != null) {
            return ActionConfirmation.manualNodeSelect(manualNodeOptions);
        }

        List<NodeOption> operatorSelectOptions = new ArrayList<>();
        ApproverSelectNodeCollector collector = new ApproverSelectNodeCollector(flowSession);
        if (flowSession.getCurrentNode().getType().equalsIgnoreCase(StartNode.NODE_TYPE)) {
            // 发起人设定模式：开始节点先收集 INITIATOR_SELECT，再收集下游 APPROVER_SELECT
            InitiatorSelectNodeService initiatorSelectNodeService = new InitiatorSelectNodeService(flowSession);
            initiatorSelectNodeService.fetchNodes();
            operatorSelectOptions.addAll(initiatorSelectNodeService.getOperatorSelectNodes());
        }
        operatorSelectOptions.addAll(collector.collect(nextNodes));
        return ActionConfirmation.operatorSelect(operatorSelectOptions);
    }
}
