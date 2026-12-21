package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.diagnostic.OperatorIdentityWarnLog;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.manager.WorkflowStrategyManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.pojo.body.IFlowActionAdvice;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.service.FlowRecordService;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;

import java.util.Map;

/**
 * 动作会话装载器。
 *
 * <p>唯一真源：正式办理（{@link FlowActionService}）与只读预检（{@link FlowActionPrecheckService}）
 * 共用同一套操作人加载、记录校验、流程运行时与权限校验、节点/动作查找、表单与意见转换、
 * 以及 {@link FlowSession} 创建流程，避免新增校验字段或意见字段时两条路径漂移。
 *
 * <p>本装载器只负责构建会话，不落库、不产生事件、不写入审批人分配；由调用方决定
 * 是否在 {@link FlowActionSessionContext#verifySession()} 之前执行分配。
 */
public class FlowActionSessionLoader {

    private final FlowOperatorGateway flowOperatorGateway;
    private final FlowRecordService flowRecordService;
    private final WorkflowService workflowService;
    private final IRepositoryHolder repositoryHolder;
    private final boolean allowDisabledAction;

    public FlowActionSessionLoader(IRepositoryHolder repositoryHolder) {
        this(repositoryHolder, false);
    }

    public FlowActionSessionLoader(IRepositoryHolder repositoryHolder, boolean allowDisabledAction) {
        this.flowOperatorGateway = repositoryHolder.getFlowOperatorGateway();
        this.flowRecordService = repositoryHolder.getFlowRecordService();
        this.workflowService = repositoryHolder.getWorkflowService();
        this.repositoryHolder = repositoryHolder;
        this.allowDisabledAction = allowDisabledAction;
    }

    /**
     * 按请求声明装载动作会话。
     *
     * @param recordId 流程记录 id
     * @param requestFormData 请求表单数据
     * @param advice 审批意见（正式办理与只读预检共用统一读取契约）
     * @return 装载后的会话上下文
     */
    public FlowActionSessionContext load(long recordId, Map<String, Object> requestFormData, IFlowActionAdvice advice) {
        // 验证当前用户（按请求声明的身份加载，issue #288）
        IFlowOperator currentOperator = flowOperatorGateway.get(
                OperatorKey.of(advice.getOperatorId(), advice.getOperatorIdentity()));
        // 审批入口同样检查身份是否真的生效，避免下游未覆盖带身份的取人方法时静默降级（issue #288 评审修复）
        OperatorIdentityWarnLog.getInstance().warnOnce(
                advice.getOperatorId(), advice.getOperatorIdentity(), currentOperator);
        if (currentOperator == null) {
            throw FlowNotFoundException.operator(advice.getOperatorId());
        }

        FlowRecord flowRecord = flowRecordService.getFlowRecord(recordId);
        if (flowRecord == null) {
            throw FlowNotFoundException.record(recordId);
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

        WorkflowStrategyManager workflowStrategyManager = workflow.strategyManager();
        workflowStrategyManager.verifyOperator(currentOperator,
                flowRecord.getCurrentOperatorId(), flowRecord.getCurrentOperatorIdentity());

        IFlowNode currentNode = workflow.getFlowNode(flowRecord.getNodeId());
        if (currentNode == null) {
            throw FlowNotFoundException.node(flowRecord.getNodeId());
        }

        IFlowAction flowAction = currentNode.actionManager().getActionById(advice.getActionId());
        if (flowAction == null || (!flowAction.enable() && !allowDisabledAction)) {
            throw FlowNotFoundException.action(advice.getActionId());
        }

        FormData formData = new FormData(workflow.getForm());
        formData.reset(requestFormData);
        FlowAdvice flowAdvice = FlowAdvice.from(workflow, flowAction, advice);

        FlowSession session = flowRecord.createFlowSession(this.repositoryHolder, workflow,
                currentOperator, createdOperator, currentOperator, formData, flowAdvice);
        return new FlowActionSessionContext(flowRecord, flowAction, flowAdvice, session);
    }
}
