package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.action.actions.service.ApproverSelectNodeCollector;
import com.codingapi.flow.action.actions.service.InitiatorSelectNodeService;
import com.codingapi.flow.action.actions.service.ManualNodeSelectResolver;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.pojo.request.FlowActionPrecheckItem;
import com.codingapi.flow.pojo.request.FlowActionPrecheckRequest;
import com.codingapi.flow.pojo.response.FlowActionPrecheckResult;
import com.codingapi.flow.pojo.response.NodeOption;
import com.codingapi.flow.session.FlowSession;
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

        // 与办理接口保持同一会话校验口径（表单必填、意见必填、退回目标等）
        context.verifySession();

        List<NodeOption> options = new ArrayList<>();
        if (!(context.getFlowAction() instanceof PassAction)) {
            return new FlowActionPrecheckResult(item.getRecordId(), options);
        }

        FlowSession session = context.getFlowSession();
        List<IFlowNode> nextNodes = session.matchNextNodes();

        // 与 PassAction 一致：唯一直接下游为人工节点且本次未指定分支时，第一步需要人工选择分支，
        // 不再继续收集各分支内的审批人设定节点
        List<NodeOption> manualNodeOptions = new ManualNodeSelectResolver(session).resolve(nextNodes);
        if (manualNodeOptions != null) {
            return new FlowActionPrecheckResult(item.getRecordId(), true, manualNodeOptions, options);
        }

        ApproverSelectNodeCollector collector = new ApproverSelectNodeCollector(session);
        if (session.getCurrentNode().getType().equalsIgnoreCase(StartNode.NODE_TYPE)) {
            // 发起人设定模式：开始节点与 PassAction 一致，先收集 INITIATOR_SELECT，再收集下游 APPROVER_SELECT
            InitiatorSelectNodeService initiatorSelectNodeService = new InitiatorSelectNodeService(session);
            initiatorSelectNodeService.fetchNodes();
            options.addAll(initiatorSelectNodeService.getOperatorSelectNodes());
        }
        options.addAll(collector.collect(nextNodes));
        return new FlowActionPrecheckResult(item.getRecordId(), options);
    }
}
