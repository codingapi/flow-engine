package com.codingapi.flow.service.impl;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.event.FlowRecordStartEvent;
import com.codingapi.flow.event.FlowRecordTodoEvent;
import com.codingapi.flow.event.IFlowEvent;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowPermissionException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentityGuard;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;
import com.codingapi.flow.event.FlowEventPublisher;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 创建流程服务
 */
public class FlowCreateService {

    private final FlowCreateRequest request;
    private final FlowOperatorGateway flowOperatorGateway;
    private final WorkflowService workflowService;
    private final IRepositoryHolder repositoryHolder;

    public FlowCreateService(FlowCreateRequest request, IRepositoryHolder repositoryHolder) {
        this.request = request;
        this.flowOperatorGateway = repositoryHolder.getFlowOperatorGateway();
        this.workflowService = repositoryHolder.getWorkflowService();
        this.repositoryHolder = repositoryHolder;
    }

    public long create() {
        request.verify();
        Workflow workflow = workflowService.getWorkflowByCode(request.getWorkCode());
        if (workflow == null) {
            throw FlowNotFoundException.workflow(request.getWorkCode());
        }
        if (workflow.isDisable()) {
            throw FlowStateException.workflowAlreadyDisable(request.getWorkCode());
        }
        workflow.verify();
        // 获取或创建运行时快照
        WorkflowRuntime workflowRuntime = workflowService.getOrCreateWorkflowRuntime(workflow);
        FlowRuntimeScriptLocalCache.getInstance().set(workflowRuntime.getScripts());
        // 验证当前用户（按请求声明的身份加载，同一人不同身份是不同参与人）
        IFlowOperator currentOperator = flowOperatorGateway.get(request.getOperatorId(), request.getOperatorIdentity());
        // 发起入口同样要检查身份是否真的生效：下游未覆盖带身份的取人方法时身份会被静默丢弃（issue #288 评审修复）
        OperatorIdentityGuard.check(request.getOperatorId(), request.getOperatorIdentity(), currentOperator);
        if (!workflow.matchCreatedOperator(currentOperator)) {
            throw FlowPermissionException.accessDenied("create workflow");
        }
        // 构建表单数据
        FormData formData = new FormData(workflow.getForm());
        formData.reset(request.getFormData());

        StartNode currentNode = (StartNode) workflow.getStartNode();
        IFlowAction action = currentNode.actionManager().getActionById(request.getActionId());
        FlowSession session = FlowSession.startSession(this.repositoryHolder, currentOperator, workflow, currentNode, action, formData, workflowRuntime.getId());

        List<FlowRecord> flowRecords = currentNode.generateCurrentRecords(session);

        // 如果存在父流程，则同步更新到该子流程上
        if (this.request.isSubProcess()) {
            flowRecords.forEach(flowRecord -> {
                flowRecord.setParentId(this.request.getParentRecordId());
            });
        }

        // 支持手动传入流程标题：非空时覆盖默认流程定义标题（issue #197）
        if (StringUtils.hasText(request.getWorkTitle()) && !flowRecords.isEmpty()) {
            flowRecords.forEach(flowRecord -> flowRecord.setWorkTitle(request.getWorkTitle()));
        }

        currentNode.verifySession(session);

        if (flowRecords.size() > 1) {
            throw FlowExecutionException.createRecordSizeError();
        }

        // 校验并持久化 INITIATOR_SELECT 节点的操作人分配（含可选人员范围校验）
        boolean hasSelectOperators = request.getOperatorSelectOperators() != null
                && !request.getOperatorSelectOperators().isEmpty();
        boolean hasSelectIds = request.getOperatorSelectMap() != null
                && !request.getOperatorSelectMap().isEmpty();
        if ((hasSelectOperators || hasSelectIds) && !flowRecords.isEmpty()) {
            String processId = flowRecords.get(0).getProcessId();
            if (hasSelectOperators) {
                // 携带身份的分配优先：同一人员的两个身份是两项，不会被合并（issue #288 衍生 / #292）
                OperatorAssignmentService.validateAndSaveOperators(session, processId,
                        request.getOperatorSelectOperators());
            } else {
                OperatorAssignmentService.validateAndSave(session, processId, request.getOperatorSelectMap());
            }
        }

        repositoryHolder.saveRecords(flowRecords);

        List<IFlowEvent> events = new ArrayList<>();
        for (FlowRecord flowRecord : flowRecords) {
            events.add(new FlowRecordStartEvent(flowRecord, session.isMock()));
            events.add(new FlowRecordTodoEvent(flowRecord, session.isMock()));
        }

        // 推送事件
        for (IFlowEvent event : events) {
            FlowEventPublisher.push(event);
        }

        FlowRecord currentRecord = flowRecords.get(0);
        return currentRecord.getId();
    }
}
