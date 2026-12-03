package com.codingapi.flow.service;

import com.codingapi.flow.action.ActionType;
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
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityContext;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 办理人身份留痕的流程级测试（issue #306）。
 *
 * <p>核心回归：记录被办结后必须留下「本次办理人」的 {@code handleOperatorId/Name/Identity}，
 * 与「待办归属身份」{@code currentOperatorIdentity} 互不覆盖。此前 {@code update()} 不写任何身份字段，
 * 导致最后一步办理身份（没有下游记录可承载）彻底丢失。
 */
class HandleOperatorIdentityFlowTest {

    private static final long INITIATOR = 1;
    private static final long APPROVER = 2;

    private static final String DEPARTMENT_1 = "department1";
    private static final String DEPARTMENT_2 = "department2";

    private MyFlowServiceFactory factory;
    private final Map<String, Object> data = Map.of("name", "lorne");

    @BeforeEach
    void setUp() {
        // issue #297：USER_ONLY 下同一人换身份可以办理自己的待办，与 issue #306 的复现场景一致
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        factory = new MyFlowServiceFactory();
        factory.userGateway.save(new User(INITIATOR, "initiator"));
        factory.userGateway.save(new User(APPROVER, "approver"));
        GatewayContext.getInstance().setFlowOperatorGateway(factory.userGateway);
    }

    @AfterEach
    void tearDown() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.STRICT);
    }

    /**
     * 测试目标：最后一步办理时，办理人身份必须留痕。
     * 前置条件：Start -> Approval(审批人固定为 APPROVER) -> End，开始节点归属身份为 department1、审批人归属为默认身份。
     * 执行步骤：department1 发起并提交，APPROVER 以 department2 身份审批通过（流程结束，无下游记录）。
     * 期望断言：该记录 currentOperatorIdentity 仍为空（归属身份不被改写），
     * handleOperatorId=APPROVER、handleOperatorIdentity=department2。
     */
    @Test
    void should_record_handle_operator_when_finishing_last_step() {
        Workflow workflow = saveFlow("handle-identity-last", APPROVER);

        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        FlowRecord approvalRecord = todoRecordOf(APPROVER);
        assertEquals(OperatorIdentity.DEFAULT.value(), approvalRecord.getCurrentOperatorIdentity(),
                "固定审批人脚本只返回 id，归属身份应为默认身份");

        pass(workflow, approvalRecord.getId(), APPROVER, DEPARTMENT_2);

        FlowRecord done = factory.flowRecordRepository.get(approvalRecord.getId());
        assertTrue(done.isDone(), "记录应已办结");
        assertEquals(OperatorIdentity.DEFAULT.value(), done.getCurrentOperatorIdentity(),
                "归属身份不能被办理行为改写");
        assertEquals(APPROVER, done.getHandleOperatorId(), "办理人应留痕");
        assertEquals("approver", done.getHandleOperatorName(), "办理人名称应留痕");
        assertEquals(DEPARTMENT_2, done.getHandleOperatorIdentity(), "办理人身份应留痕");
    }

    /**
     * 测试目标：中间节点办理同样留痕，且与下游记录的提交身份一致。
     * 前置条件：Start -> Approval1(APPROVER) -> Approval2(INITIATOR) -> End。
     * 执行步骤：department1 发起，APPROVER 以 department2 通过中间节点。
     * 期望断言：中间记录 handleOperatorIdentity=department2；下游待办的 submitOperatorIdentity=department2。
     */
    @Test
    void should_record_handle_operator_when_finishing_middle_step() {
        Workflow workflow = saveTwoApprovalFlow("handle-identity-middle");

        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        FlowRecord middleRecord = todoRecordOf(APPROVER);
        pass(workflow, middleRecord.getId(), APPROVER, DEPARTMENT_2);

        FlowRecord done = factory.flowRecordRepository.get(middleRecord.getId());
        assertEquals(DEPARTMENT_2, done.getHandleOperatorIdentity(), "中间节点办理身份应留痕");

        FlowRecord nextRecord = todoRecordOf(INITIATOR);
        assertEquals(DEPARTMENT_2, nextRecord.getSubmitOperatorIdentity(),
                "下游记录的提交身份应与办理身份一致");
    }

    /**
     * 测试目标：暂存不是办理，不得写入办理人。
     * 前置条件：同上单审批节点流程，APPROVER 存在待办。
     * 执行步骤：APPROVER 以 department2 身份执行「保存」动作。
     * 期望断言：记录仍为待办，handleOperator* 保持默认空值。
     */
    @Test
    void should_not_record_handle_operator_when_saving_draft() {
        Workflow workflow = saveFlow("handle-identity-save", APPROVER);

        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        FlowRecord approvalRecord = todoRecordOf(APPROVER);
        save(workflow, approvalRecord.getId(), APPROVER, DEPARTMENT_2);

        FlowRecord saved = factory.flowRecordRepository.get(approvalRecord.getId());
        assertTrue(saved.isTodo(), "暂存后记录仍为待办");
        assertEquals(0L, saved.getHandleOperatorId(), "暂存不应写办理人 id");
        assertEquals(OperatorIdentity.DEFAULT.value(), saved.getHandleOperatorIdentity(), "暂存不应写办理人身份");
    }

    // ==================== 流程构建 ====================

    /**
     * 构建 Start(可撤回) -> Approval(指定审批人) -> End 的流程。
     */
    private Workflow saveFlow(String code, long... approverIds) {
        StartNode startNode = startNode(code);
        ApprovalNode approvalNode = approvalNode(code, "审批", approverIds);

        Workflow workflow = WorkflowBuilder.builder()
                .title("办理人身份留痕流程")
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

    /**
     * 构建 Start(可撤回) -> Approval1(APPROVER) -> Approval2(INITIATOR) -> End 的流程。
     */
    private Workflow saveTwoApprovalFlow(String code) {
        Workflow workflow = WorkflowBuilder.builder()
                .title("办理人身份留痕流程")
                .code(code)
                .createdOperator(new User(INITIATOR, "initiator"))
                .form(form(code))
                .addNode(startNode(code))
                .addNode(approvalNode(code, "一级审批", APPROVER))
                .addNode(approvalNode(code, "二级审批", INITIATOR))
                .addNode(EndNode.builder().build())
                .build();
        factory.workflowService.saveWorkflow(workflow);
        return workflow;
    }

    private StartNode startNode(String code) {
        return StartNode.builder()
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(fieldPermission(code))
                        .addStrategy(new RevokeStrategy(true, RevokeStrategy.Type.REVOKE_CURRENT))
                        .build())
                .actions(ActionBuilder.builder()
                        .addAction(CustomAction.defaultAction())
                        .build())
                .build();
    }

    private ApprovalNode approvalNode(String code, String name, long... approverIds) {
        return ApprovalNode.builder()
                .name(name)
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(fieldPermission(code))
                        .addStrategy(new OperatorLoadStrategy(FlowGroovyScriptFactory
                                .createOperatorLoadScript("def run(request){return [" + joinIds(approverIds) + "]}")
                                .getKey()))
                        .build())
                .build();
    }

    private String joinIds(long... ids) {
        return Arrays.stream(ids).mapToObj(String::valueOf).collect(Collectors.joining(","));
    }

    private FlowForm form(String code) {
        return FlowFormBuilder.builder()
                .name("办理人身份留痕流程")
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
        doAction(workflow, recordId, startAction(workflow), INITIATOR, operatorIdentity);
    }

    private void pass(Workflow workflow, long recordId, long operatorId, String operatorIdentity) {
        IFlowAction passAction = approvalAction(workflow, ActionType.PASS);
        doAction(workflow, recordId, passAction, operatorId, operatorIdentity);
    }

    private void save(Workflow workflow, long recordId, long operatorId, String operatorIdentity) {
        IFlowAction saveAction = approvalAction(workflow, ActionType.SAVE);
        doAction(workflow, recordId, saveAction, operatorId, operatorIdentity);
    }

    private void doAction(Workflow workflow, long recordId, IFlowAction action, long operatorId, String operatorIdentity) {
        FlowAdviceBody advice = new FlowAdviceBody(action.id(), action.title(), operatorId);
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

    /**
     * 取审批节点的指定类型动作（只取第一个审批节点，二级流程的审批动作保持一致）。
     */
    private IFlowAction approvalAction(Workflow workflow, ActionType actionType) {
        return workflow.getNodes().stream()
                .filter(node -> node instanceof ApprovalNode)
                .findFirst()
                .map(node -> node.actionManager().getActionByType(actionType.name()))
                .orElseThrow();
    }

    private FlowRecord todoRecordOf(long operatorId) {
        List<FlowRecord> records = factory.flowRecordRepository.findTodoByOperator(operatorId);
        assertEquals(1, records.size(), "操作人应有且仅有一条待办");
        return records.get(0);
    }
}
