package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.error.ErrorThrow;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowPermissionException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.manager.OperatorManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentityGuard;
import com.codingapi.flow.pojo.request.FlowPrecheckRequest;
import com.codingapi.flow.pojo.response.PrecheckNode;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.service.FlowRecordService;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.strategy.node.OperatorSelectType;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 流程预检服务（issue #296）
 * <p>
 * 预测<b>直接下一节点</b>的审批人来源，供发起页/审批页在提交前提示用户。
 * 只复用取人脚本与人员范围脚本的既有能力，不生成记录、不推送事件、不写分配关系，
 * 也不因为人员为空抛业务异常——空结果本身就是要交给业务层展示的信息。
 */
public class FlowPrecheckService {

    private final FlowPrecheckRequest request;
    private final IRepositoryHolder repositoryHolder;
    private final FlowOperatorGateway flowOperatorGateway;
    private final FlowRecordService flowRecordService;
    private final WorkflowService workflowService;

    public FlowPrecheckService(FlowPrecheckRequest request, IRepositoryHolder repositoryHolder) {
        this.request = request;
        this.repositoryHolder = repositoryHolder;
        this.flowOperatorGateway = repositoryHolder.getFlowOperatorGateway();
        this.flowRecordService = repositoryHolder.getFlowRecordService();
        this.workflowService = repositoryHolder.getWorkflowService();
    }

    public List<PrecheckNode> precheck() {
        request.verify();
        FlowSession session = request.isCreateScene() ? createSession() : actionSession();
        List<IFlowNode> nextNodes = session.matchNextNodes();
        if (nextNodes == null || nextNodes.isEmpty()) {
            return List.of();
        }
        List<PrecheckNode> result = new ArrayList<>(nextNodes.size());
        for (IFlowNode nextNode : nextNodes) {
            result.add(inspect(nextNode, session));
        }
        return result;
    }

    /**
     * 发起场景：与 {@code FlowCreateService} 同口径地构建会话，但不保存任何数据。
     */
    private FlowSession createSession() {
        Workflow workflow = workflowService.getWorkflowByCode(request.getWorkCode());
        if (workflow == null) {
            throw FlowNotFoundException.workflow(request.getWorkCode());
        }
        if (workflow.isDisable()) {
            throw FlowStateException.workflowAlreadyDisable(request.getWorkCode());
        }
        workflow.verify();
        // 预检只读：运行时快照不存在时就地构造，不落库（getOrCreate 会写入）
        WorkflowRuntime workflowRuntime = workflowService.getWorkflowRuntime(workflow.getId(), workflow.getUpdatedTime());
        if (workflowRuntime == null) {
            workflowRuntime = new WorkflowRuntime(workflow);
        }
        FlowRuntimeScriptLocalCache.getInstance().set(workflowRuntime.getScripts());

        IFlowOperator currentOperator = loadCurrentOperator();
        if (!workflow.matchCreatedOperator(currentOperator)) {
            throw FlowPermissionException.accessDenied("create workflow");
        }
        FormData formData = new FormData(workflow.getForm());
        formData.reset(request.getFormData() == null ? Map.of() : request.getFormData());

        StartNode startNode = (StartNode) workflow.getStartNode();
        IFlowAction action = startNode.actionManager().getActionById(request.getActionId());
        return FlowSession.startSession(repositoryHolder, currentOperator, workflow, startNode, action,
                formData, workflowRuntime.getId());
    }

    /**
     * 审批场景：只能预检当前用户有权办理的待办，避免越权读取下游人员信息。
     */
    private FlowSession actionSession() {
        FlowRecord flowRecord = flowRecordService.getFlowRecord(request.getRecordId());
        if (flowRecord == null) {
            throw FlowNotFoundException.record(request.getRecordId());
        }
        if (!flowRecord.isTodo()) {
            throw FlowStateException.recordAlreadyDone();
        }
        IFlowOperator currentOperator = loadCurrentOperator();

        WorkflowRuntime workflowRuntime = workflowService.getWorkflowRuntime(flowRecord.getWorkRuntimeId());
        if (workflowRuntime == null) {
            throw FlowNotFoundException.workflow(flowRecord.getWorkRuntimeId() + " not found");
        }
        FlowRuntimeScriptLocalCache.getInstance().set(workflowRuntime.getScripts());
        Workflow workflow = workflowRuntime.toWorkflow();

        workflow.strategyManager().verifyOperator(currentOperator, flowRecord.getCurrentOperatorId(),
                flowRecord.getCurrentOperatorIdentity());

        IFlowNode currentNode = workflow.getFlowNode(flowRecord.getNodeId());
        if (currentNode == null) {
            throw FlowNotFoundException.node(flowRecord.getNodeId());
        }
        IFlowOperator createdOperator = flowOperatorGateway.get(flowRecord.getCreateOperatorId(),
                flowRecord.getCreateOperatorIdentity());
        OperatorIdentityGuard.check(flowRecord.getCreateOperatorId(),
                flowRecord.getCreateOperatorIdentity(), createdOperator);

        FormData formData = new FormData(workflow.getForm());
        Map<String, Object> data = request.getFormData() != null
                ? request.getFormData()
                : (flowRecord.getFormData() == null ? Map.of() : flowRecord.getFormData());
        formData.reset(data);

        FlowAdvice advice = new FlowAdvice();
        advice.setAction(currentNode.actionManager().getActionById(request.getActionId()));
        return flowRecord.createFlowSession(repositoryHolder, workflow, currentOperator, createdOperator,
                currentOperator, formData, advice);
    }

    private IFlowOperator loadCurrentOperator() {
        IFlowOperator currentOperator = flowOperatorGateway.get(request.getOperatorId(), request.getOperatorIdentity());
        OperatorIdentityGuard.check(request.getOperatorId(), request.getOperatorIdentity(), currentOperator);
        if (currentOperator == null) {
            throw FlowNotFoundException.operator(request.getOperatorId());
        }
        return currentOperator;
    }

    /**
     * 检查单个下一节点：人员从哪来、是否已确定、是否需要用户选择。
     */
    private PrecheckNode inspect(IFlowNode node, FlowSession session) {
        PrecheckNode result = new PrecheckNode();
        result.setNodeId(node.getId());
        result.setNodeName(node.getName());
        result.setNodeType(node.getType());
        OperatorSelectType selectType = node.strategyManager().getOperatorSelectType();
        OperatorSelectType actualSelectType = selectType == null ? OperatorSelectType.SCRIPT : selectType;
        result.setSelectType(actualSelectType.name());
        result.setMaxOperatorCount(node.strategyManager().getMaxOperatorCount());

        FlowSession nodeSession = session.updateSession(node);
        try {
            OperatorManager operatorManager = node.strategyManager().loadOperators(nodeSession);
            if (!operatorManager.isEmpty()) {
                result.setResolved(true);
                result.setOperators(operatorManager.getOperators());
                return result;
            }
            if (actualSelectType == OperatorSelectType.INITIATOR_SELECT
                    || actualSelectType == OperatorSelectType.APPROVER_SELECT) {
                // 设定模式在提交前本就没有分配数据，返回可选范围让业务方渲染选择器；
                // 范围为空表示不限范围（可选任意人）
                result.setCandidates(node.strategyManager().loadOperatorRange(nodeSession));
                result.setSelectable(true);
                return result;
            }
            // 脚本模式取人为空：透传「异常提示」文案，预检本身不阻断
            ErrorThrow errorThrow = node.strategyManager().errorTrigger(nodeSession);
            if (errorThrow != null && errorThrow.isPrompt()) {
                result.setMessage(errorThrow.getMessage());
            }
        } catch (Exception e) {
            // 预检不中断调用方：单个节点脚本异常以结果形式返回
            result.setError(true);
            result.setMessage(e.getMessage());
        }
        return result;
    }
}
