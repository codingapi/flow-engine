package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.action.actions.service.ApproverSelectNodeCollector;
import com.codingapi.flow.action.actions.service.InitiatorSelectNodeService;
import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.diagnostic.OperatorIdentityWarnLog;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.pojo.request.FlowActionPrecheckAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionPrecheckItem;
import com.codingapi.flow.pojo.request.FlowActionPrecheckRequest;
import com.codingapi.flow.pojo.response.FlowActionPrecheckResult;
import com.codingapi.flow.pojo.response.NodeOption;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.service.FlowRecordService;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 流程动作只读预检服务。
 *
 * <p>职责：在真正提交前回答「这一批待办按本次意见提交时，下游还需要为哪些
 * APPROVER_SELECT 节点设定审批人」。与 {@link PassAction} 共用
 * {@link ApproverSelectNodeCollector} 作为需求收集的唯一真源，
 * 预检结果与实际提交返回的 {@code OPERATOR_SELECT} 口径一致。
 *
 * <p>本服务严格只读：不落库、不推进流程、不产生事件，也不修改记录与分配关系。
 * 校验顺序与 {@link FlowActionService} 对齐（操作人存在性、记录存在且为待办、
 * 流程运行时、办理权限、节点与动作存在、会话校验）。
 */
public class FlowActionPrecheckService {

    private final FlowActionPrecheckRequest request;
    private final FlowOperatorGateway flowOperatorGateway;
    private final FlowRecordService flowRecordService;
    private final WorkflowService workflowService;
    private final IRepositoryHolder repositoryHolder;

    public FlowActionPrecheckService(FlowActionPrecheckRequest request, IRepositoryHolder repositoryHolder) {
        this.request = request;
        this.flowOperatorGateway = repositoryHolder.getFlowOperatorGateway();
        this.flowRecordService = repositoryHolder.getFlowRecordService();
        this.workflowService = repositoryHolder.getWorkflowService();
        this.repositoryHolder = repositoryHolder;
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
        FlowActionPrecheckAdviceBody advice = item.getAdvice();

        // 验证当前用户（按请求声明的身份加载，与 FlowActionService 保持一致）
        IFlowOperator currentOperator = flowOperatorGateway.get(
                OperatorKey.of(advice.getOperatorId(), advice.getOperatorIdentity()));
        OperatorIdentityWarnLog.getInstance().warnOnce(
                advice.getOperatorId(), advice.getOperatorIdentity(), currentOperator);
        if (currentOperator == null) {
            throw FlowNotFoundException.operator(advice.getOperatorId());
        }

        FlowRecord flowRecord = flowRecordService.getFlowRecord(item.getRecordId());
        if (flowRecord == null) {
            throw FlowNotFoundException.record(item.getRecordId());
        }
        if (!flowRecord.isTodo()) {
            throw FlowStateException.recordAlreadyDone();
        }

        // 发起人按记录中的身份回查，避免同一 id 的不同身份拿到同一个操作者实例
        IFlowOperator createdOperator = flowOperatorGateway.get(
                OperatorKey.of(flowRecord.getCreateOperatorId(), flowRecord.getCreateOperatorIdentity()));
        OperatorIdentityWarnLog.getInstance().warnOnce(
                flowRecord.getCreateOperatorId(), flowRecord.getCreateOperatorIdentity(), createdOperator);

        WorkflowRuntime workflowRuntime = workflowService.getWorkflowRuntime(flowRecord.getWorkRuntimeId());
        if (workflowRuntime == null) {
            throw FlowNotFoundException.workflow(flowRecord.getWorkRuntimeId() + " not found");
        }

        FlowRuntimeScriptLocalCache.getInstance().set(workflowRuntime.getScripts());
        Workflow workflow = workflowRuntime.toWorkflow();

        workflow.strategyManager().verifyOperator(currentOperator,
                flowRecord.getCurrentOperatorId(), flowRecord.getCurrentOperatorIdentity());

        IFlowNode currentNode = workflow.getFlowNode(flowRecord.getNodeId());
        if (currentNode == null) {
            throw FlowNotFoundException.node(flowRecord.getNodeId());
        }

        IFlowAction flowAction = currentNode.actionManager().getActionById(advice.getActionId());
        if (flowAction == null || !flowAction.enable()) {
            throw FlowNotFoundException.action(advice.getActionId());
        }

        // 构建表单数据与审批意见（不接受本次选择结果，见 FlowActionPrecheckAdviceBody 注释）
        FormData formData = new FormData(workflow.getForm());
        formData.reset(item.getFormData());
        FlowAdvice flowAdvice = toFlowAdvice(workflow, flowAction, advice);

        FlowSession session = flowRecord.createFlowSession(this.repositoryHolder, workflow,
                currentOperator, createdOperator, currentOperator, formData, flowAdvice);

        // 与办理接口保持同一会话校验口径（表单必填、意见必填、退回目标等）
        currentNode.verifySession(session);

        List<NodeOption> options = collectRequirements(session, currentNode, flowAction);
        return new FlowActionPrecheckResult(item.getRecordId(), options);
    }

    /**
     * 收集本次提交实际需要设定的下游操作人节点。
     *
     * <p>仅通过动作（{@link PassAction}）会返回 {@code OPERATOR_SELECT}，其他动作不收集；
     * 开始节点与 PassAction 一致：先收集 INITIATOR_SELECT，再收集下游 APPROVER_SELECT。
     */
    private List<NodeOption> collectRequirements(FlowSession session, IFlowNode currentNode, IFlowAction flowAction) {
        List<NodeOption> options = new ArrayList<>();
        if (!(flowAction instanceof PassAction)) {
            return options;
        }
        List<IFlowNode> nextNodes = session.matchNextNodes();
        ApproverSelectNodeCollector collector = new ApproverSelectNodeCollector(session);
        if (currentNode.getType().equalsIgnoreCase(StartNode.NODE_TYPE)) {
            InitiatorSelectNodeService initiatorSelectNodeService = new InitiatorSelectNodeService(session);
            initiatorSelectNodeService.fetchNodes();
            options.addAll(initiatorSelectNodeService.getOperatorSelectNodes());
        }
        options.addAll(collector.collect(nextNodes));
        return options;
    }

    private FlowAdvice toFlowAdvice(Workflow workflow, IFlowAction flowAction, FlowActionPrecheckAdviceBody advice) {
        FlowAdvice flowAdvice = new FlowAdvice();
        flowAdvice.setAdvice(advice.getAdvice());
        flowAdvice.setSignKey(advice.getSignKey());
        flowAdvice.setAction(flowAction);
        if (advice.getForwardOperatorIds() != null && !advice.getForwardOperatorIds().isEmpty()) {
            flowAdvice.setForwardOperators(GatewayContext.getInstance().findByIds(advice.getForwardOperatorIds()));
        }
        if (StringUtils.hasText(advice.getBackNodeId())) {
            flowAdvice.setBackNode(workflow.getFlowNode(advice.getBackNodeId()));
        }
        if (StringUtils.hasText(advice.getManualNodeId())) {
            flowAdvice.setManualNode(workflow.getFlowNode(advice.getManualNodeId()));
        }
        return flowAdvice;
    }
}