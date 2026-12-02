package com.codingapi.flow.service.impl;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.context.ActionResponseContext;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.manager.WorkflowStrategyManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentityGuard;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.response.ActionResponse;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.service.FlowRecordService;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;

/**
 * 节点动作服务
 */
public class FlowActionService {

    private final FlowActionRequest request;
    private final FlowOperatorGateway flowOperatorGateway;
    private final FlowRecordService flowRecordService;
    private final WorkflowService workflowService;

    private final IRepositoryHolder repositoryHolder;

    private final boolean allowDisabledAction;

    public FlowActionService(FlowActionRequest request,IRepositoryHolder repositoryHolder) {
        this(request, repositoryHolder, false);
    }

    public FlowActionService(FlowActionRequest request, IRepositoryHolder repositoryHolder, boolean allowDisabledAction) {
        this.request = request;
        this.flowOperatorGateway = repositoryHolder.getFlowOperatorGateway();
        this.flowRecordService = repositoryHolder.getFlowRecordService();
        this.workflowService = repositoryHolder.getWorkflowService();
        this.repositoryHolder = repositoryHolder;
        this.allowDisabledAction = allowDisabledAction;
    }

    public ActionResponse action() {
        ActionResponseContext.getInstance().clear();
        request.verify();

        // 验证当前用户（按请求声明的身份加载，issue #288）
        IFlowOperator currentOperator = flowOperatorGateway.get(
                request.getAdvice().getOperatorId(), request.getAdvice().getOperatorIdentity());
        // 审批入口同样检查身份是否真的生效，避免下游未覆盖带身份的取人方法时静默降级（issue #288 评审修复）
        OperatorIdentityGuard.check(request.getAdvice().getOperatorId(), request.getAdvice().getOperatorIdentity(), currentOperator);
        if (currentOperator == null) {
            throw FlowNotFoundException.operator(request.getAdvice().getOperatorId());
        }
        FlowRecord flowRecord = flowRecordService.getFlowRecord(request.getRecordId());
        if (flowRecord == null) {
            throw FlowNotFoundException.record(request.getRecordId());
        }
        if (!flowRecord.isTodo()) {
            throw FlowStateException.recordAlreadyDone();
        }

        // 发起人按记录中的身份回查，避免同一 id 的不同身份拿到同一个操作者实例
        IFlowOperator createdOperator = flowOperatorGateway.get(
                flowRecord.getCreateOperatorId(), flowRecord.getCreateOperatorIdentity());
        OperatorIdentityGuard.check(flowRecord.getCreateOperatorId(), flowRecord.getCreateOperatorIdentity(), createdOperator);

        WorkflowRuntime workflowRuntime = workflowService.getWorkflowRuntime(flowRecord.getWorkRuntimeId());
        if (workflowRuntime == null) {
            throw FlowNotFoundException.workflow(flowRecord.getWorkRuntimeId() + " not found");
        }

        FlowRuntimeScriptLocalCache.getInstance().set(workflowRuntime.getScripts());
        Workflow workflow = workflowRuntime.toWorkflow();

        long recordOperatorId = flowRecord.getCurrentOperatorId();
        WorkflowStrategyManager workflowStrategyManager = workflow.strategyManager();
        workflowStrategyManager.verifyOperator(currentOperator, recordOperatorId, flowRecord.getCurrentOperatorIdentity());

        IFlowNode currentNode = workflow.getFlowNode(flowRecord.getNodeId());
        if (currentNode == null) {
            throw FlowNotFoundException.node(flowRecord.getNodeId());
        }
        IFlowAction flowAction = currentNode.actionManager().getActionById(request.getAdvice().getActionId());
        if (flowAction == null || (!flowAction.enable() && !allowDisabledAction)) {
            throw FlowNotFoundException.action(request.getAdvice().getActionId());
        }

        // 构建表单数据
        FormData formData = new FormData(workflow.getForm());
        formData.reset(request.getFormData());
        FlowAdvice flowAdvice = request.toFlowAdvice(workflow, flowAction);

        FlowSession session = flowRecord.createFlowSession(this.repositoryHolder,workflow,currentOperator,createdOperator,currentOperator,formData,flowAdvice);

        // 校验并持久化 APPROVER_SELECT 节点的操作人分配（含可选人员范围校验）
        if (flowAdvice.getOperatorSelectOperators() != null
                && !flowAdvice.getOperatorSelectOperators().isEmpty()) {
            // 携带身份的分配优先（issue #288 衍生 / #292）
            OperatorAssignmentService.validateAndSaveOperators(session, flowRecord.getProcessId(),
                    flowAdvice.getOperatorSelectOperators());
        } else if (flowAdvice.getOperatorSelectMap() != null
                && !flowAdvice.getOperatorSelectMap().isEmpty()) {
            OperatorAssignmentService.validateAndSave(session, flowRecord.getProcessId(),
                    flowAdvice.getOperatorSelectMap());
        }

        // 验证会话
        currentNode.verifySession(session);
        // 执行动作
        flowAction.run(session);

        return ActionResponseContext.getInstance().get();
    }
}
