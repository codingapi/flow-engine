package com.codingapi.flow.service;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.builder.ActionBuilder;
import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.pojo.body.FlowAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.strategy.node.RevokeStrategy;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 取人脚本身份落库的流程级测试（issue #303）。
 *
 * <p>核心回归：以 {@code department1} 身份发起流程，审批人由「流程创建者」脚本产生时，
 * 审批记录的 {@code currentOperatorIdentity} 必须是 {@code department1}，而不是退化为默认身份。
 */
class OperatorScriptIdentityFlowTest {

    private static final long INITIATOR = 1;
    private static final long APPROVER = 2;

    private static final String DEPARTMENT_1 = "department1";
    private static final String DEPARTMENT_2 = "department2";

    private MyFlowServiceFactory factory;
    private final Map<String, Object> data = Map.of("name", "lorne");

    @BeforeEach
    void setUp() {
        factory = new MyFlowServiceFactory();
        factory.userGateway.save(new User(INITIATOR, "initiator"));
        factory.userGateway.save(new User(APPROVER, "approver"));
        GatewayContext.getInstance().setFlowOperatorGateway(factory.userGateway);
    }

    /**
     * 测试目标：创建者脚本返回 {@code OperatorKey} 时，审批记录落创建时的身份。
     * 前置条件：流程为 Start -> Approval(脚本返回 request.getCreatedOperatorKey()) -> End。
     * 执行步骤：以 department1 身份发起并提交。
     * 期望断言：审批待办记录的 currentOperatorIdentity 为 department1。
     */
    @Test
    void should_land_created_identity_when_operator_script_returns_operator_key() {
        Workflow workflow = saveCreatorScriptFlow("script-identity-creator");

        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        FlowRecord approvalRecord = todoRecordOf(INITIATOR);
        assertEquals(INITIATOR, approvalRecord.getCurrentOperatorId());
        assertEquals(DEPARTMENT_1, approvalRecord.getCurrentOperatorIdentity(),
                "审批人身份应跟随创建时的身份");
    }

    /**
     * 测试目标：同一流程换身份发起，落库身份跟随发起身份。
     * 前置条件：同 {@link #should_land_created_identity_when_operator_script_returns_operator_key()}。
     * 执行步骤：以 department2 身份发起并提交。
     * 期望断言：审批待办记录的 currentOperatorIdentity 为 department2。
     */
    @Test
    void should_land_identity_of_current_creation_when_created_with_another_identity() {
        Workflow workflow = saveCreatorScriptFlow("script-identity-creator-2");

        long startRecordId = createFlow(workflow, DEPARTMENT_2);
        submit(workflow, startRecordId, DEPARTMENT_2);

        assertEquals(DEPARTMENT_2, todoRecordOf(INITIATOR).getCurrentOperatorIdentity());
    }

    /**
     * 测试目标：{@code request.findPreviousNodeOperators()} 在无上一节点时安全返回空列表。
     * 前置条件：取人脚本运行在开始节点，不存在前驱审批记录。
     * 执行步骤：执行脚本。
     * 期望断言：返回空列表，不抛异常。
     */
    @Test
    void should_return_empty_previous_operators_at_start_node() {
        Workflow workflow = saveCreatorScriptFlow("script-identity-previous");
        IFlowNode startNode = workflow.getStartNode();

        OperatorLoadStrategy startStrategy = new OperatorLoadStrategy(FlowGroovyScriptFactory
                .createOperatorLoadScript("def run(request){return request.findPreviousNodeOperators()}")
                .getKey());
        FormData formData = new FormData(form("script-identity-previous"));
        formData.getDataBody().set("name", "lorne");
        com.codingapi.flow.session.FlowSession session = com.codingapi.flow.session.FlowSession.startSession(
                factory.repositoryHolder, new User(INITIATOR, "initiator"), workflow, startNode,
                startAction(workflow), formData, 0);

        assertTrue(startStrategy.loadOperators(session).getOperators().isEmpty());
    }

    // ==================== 流程构建 ====================

    /**
     * 构建 Start(可撤回) -> Approval(创建者脚本，返回带身份的 OperatorKey) -> End 的流程。
     */
    private Workflow saveCreatorScriptFlow(String code) {
        StartNode startNode = StartNode.builder()
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(fieldPermission(code))
                        .addStrategy(new RevokeStrategy(true, RevokeStrategy.Type.REVOKE_CURRENT))
                        .build())
                .actions(ActionBuilder.builder()
                        .addAction(CustomAction.defaultAction())
                        .build())
                .build();

        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("创建者审批")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(fieldPermission(code))
                        .addStrategy(new OperatorLoadStrategy(FlowGroovyScriptFactory
                                .createOperatorLoadScript("def run(request){return [request.getCreatedOperatorKey()]}")
                                .getKey()))
                        .build())
                .build();

        Workflow workflow = WorkflowBuilder.builder()
                .title("取人脚本身份流程")
                .code(code)
                .createdOperator(new User(INITIATOR, "initiator"))
                .form(form(code))
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(EndNode.builder().build())
                .build();
        factory.workflowService.saveWorkflow(workflow);
        return workflow;
    }

    private FlowForm form(String code) {
        return FlowFormBuilder.builder()
                .name("取人脚本身份流程")
                .code(code)
                .addField("请假人", "name", DataType.STRING)
                .build();
    }

    private FormFieldPermissionStrategy fieldPermission(String code) {
        return new FormFieldPermissionStrategy(FormFieldPermissionsBuilder.builder()
                .addPermission(code, "name", PermissionType.WRITE)
                .build());
    }

    // ==================== 动作入口 ====================

    private long createFlow(Workflow workflow, String operatorIdentity) {
        FlowCreateRequest request = new FlowCreateRequest();
        request.setWorkCode(workflow.getCode());
        request.setFormData(data);
        request.setActionId(startAction(workflow).id());
        request.setOperatorId(INITIATOR);
        request.setOperatorIdentity(operatorIdentity);
        return factory.flowService.create(request);
    }

    private void submit(Workflow workflow, long recordId, String operatorIdentity) {
        FlowAdviceBody advice = new FlowAdviceBody(startAction(workflow).id(), "提交", INITIATOR);
        advice.setOperatorIdentity(operatorIdentity);
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(recordId);
        request.setAdvice(advice);
        factory.flowService.action(request);
    }

    private IFlowAction startAction(Workflow workflow) {
        return workflow.getStartNode().actionManager().getActions().get(0);
    }

    private FlowRecord todoRecordOf(long operatorId) {
        List<FlowRecord> records = factory.flowRecordRepository.findTodoByOperator(operatorId);
        assertEquals(1, records.size(), "操作人应有且仅有一条待办");
        return records.get(0);
    }
}
