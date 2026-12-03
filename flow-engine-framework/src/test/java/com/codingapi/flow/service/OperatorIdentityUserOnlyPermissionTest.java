package com.codingapi.flow.service;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.builder.ActionBuilder;
import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.manager.WorkflowStrategyManager;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityContext;
import com.codingapi.flow.pojo.body.FlowAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.pojo.request.FlowDeleteRequest;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.strategy.workflow.InterfereStrategy;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 不限制身份模式下的办理权限测试（issue #297）。
 *
 * <p>身份只用于脚本执行与留痕：同一个人的两个身份不再互相阻断办理；
 * 不同的人仍然被拒绝。严格模式的既有语义由 {@link OperatorIdentityPermissionTest} 覆盖。
 */
class OperatorIdentityUserOnlyPermissionTest {

    private MyFlowServiceFactory factory;
    private Workflow workflow;

    @BeforeEach
    void setUp() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);

        User user1 = User.withIdentity(1, "user1", "department1");
        User boss = new User(2, "boss");
        factory = new MyFlowServiceFactory();
        factory.userGateway.save(user1);
        factory.userGateway.save(boss);
        GatewayContext.getInstance().setFlowOperatorGateway(factory.userGateway);

        FlowForm form = FlowFormBuilder.builder()
                .name("请假流程")
                .code("leave-user-only")
                .addField("请假人", "name", DataType.STRING)
                .build();

        FormFieldPermissionsBuilder permissions = FormFieldPermissionsBuilder.builder()
                .addPermission("leave-user-only", "name", PermissionType.WRITE);

        StartNode startNode = StartNode.builder()
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(new FormFieldPermissionStrategy(permissions.build()))
                        .build())
                .actions(ActionBuilder.builder()
                        .addAction(CustomAction.defaultAction())
                        .build())
                .build();

        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("经理审批")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(new FormFieldPermissionStrategy(permissions.build()))
                        .addStrategy(new OperatorLoadStrategy(
                                FlowGroovyScriptFactory.createOperatorLoadScript("def run(request){return [2]}").getKey()))
                        .build())
                .build();

        EndNode endNode = EndNode.builder().build();

        workflow = WorkflowBuilder.builder()
                .title("请假流程")
                .code("leave-user-only")
                .createdOperator(user1)
                .form(form)
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(endNode)
                .build();
        factory.workflowService.saveWorkflow(workflow);
    }

    @AfterEach
    void tearDown() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.STRICT);
    }

    private Map<String, Object> formData() {
        return Map.of("name", "lorne");
    }

    private List<IFlowAction> startActions() {
        return workflow.getStartNode().actionManager().getActions();
    }

    private long createFlow(String operatorIdentity) {
        FlowCreateRequest request = new FlowCreateRequest();
        request.setWorkCode(workflow.getCode());
        request.setFormData(formData());
        request.setActionId(startActions().get(0).id());
        request.setOperatorId(1);
        request.setOperatorIdentity(operatorIdentity);
        return factory.flowService.create(request);
    }

    private void action(long recordId, long operatorId, String operatorIdentity) {
        FlowActionRequest actionRequest = new FlowActionRequest();
        actionRequest.setFormData(formData());
        actionRequest.setRecordId(recordId);
        FlowAdviceBody advice = new FlowAdviceBody(startActions().get(0).id(), "同意", operatorId);
        advice.setOperatorIdentity(operatorIdentity);
        actionRequest.setAdvice(advice);
        factory.flowService.action(actionRequest);
    }

    /**
     * 单元层面：USER_ONLY 下只比人员，忽略身份；换一个人仍然拒绝。
     */
    @Test
    void should_match_only_user_id_in_user_only_mode() {
        WorkflowStrategyManager manager = new WorkflowStrategyManager(List.of(new InterfereStrategy()));

        assertDoesNotThrow(() -> manager.verifyOperator(User.withIdentity(1, "user1", "department1"), 1, "department2"));
        assertDoesNotThrow(() -> manager.verifyOperator(User.withIdentity(1, "user1", "department2"), 1, ""));
        assertThrows(FlowStateException.class,
                () -> manager.verifyOperator(User.withIdentity(2, "boss", "department1"), 1, "department1"));
    }

    /**
     * 审批：同一人换身份可以办理自己的待办，且本次操作身份被留痕到后续记录。
     */
    @Test
    void should_allow_action_with_other_identity_and_record_submit_identity() {
        long recordId = createFlow("department1");
        FlowRecord record = factory.flowRecordRepository.get(recordId);
        assertEquals("department1", record.getCurrentOperatorIdentity());

        assertDoesNotThrow(() -> action(recordId, 1, "department2"));
        assertFalse(factory.flowRecordRepository.get(recordId).isTodo(), "同人换身份办理后应已办结");

        List<FlowRecord> bossTodos = factory.flowRecordRepository.findTodoByOperator(2);
        assertEquals(1, bossTodos.size());
        assertEquals("department2", bossTodos.get(0).getSubmitOperatorIdentity(),
                "提交人身份应记录本次操作携带的身份");
    }

    /**
     * 审批：其他人以任何身份都不能办理不属于自己的待办。
     */
    @Test
    void should_reject_other_user_in_user_only_mode() {
        long recordId = createFlow("department1");

        assertThrows(FlowStateException.class, () -> action(recordId, 2, "department1"));
        assertTrue(factory.flowRecordRepository.get(recordId).isTodo());
    }

    /**
     * 删除：同一人换身份可以删除自己的待办。
     */
    @Test
    void should_allow_delete_with_other_identity() {
        long recordId = createFlow("department1");

        assertDoesNotThrow(() -> factory.flowService.delete(new FlowDeleteRequest(recordId, 1, "department2")));
    }
}
