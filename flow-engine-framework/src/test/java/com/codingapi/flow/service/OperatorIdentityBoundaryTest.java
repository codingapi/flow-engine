package com.codingapi.flow.service;

import com.codingapi.flow.action.ActionType;
import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.builder.ActionBuilder;
import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityContext;
import com.codingapi.flow.pojo.body.FlowAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.pojo.request.FlowRevokeRequest;
import com.codingapi.flow.pojo.request.FlowUrgeRequest;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.node.MultiOperatorAuditStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.strategy.node.RevokeStrategy;
import com.codingapi.flow.strategy.node.SameOperatorAuditStrategy;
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
 * 身份边界行为测试（issue #295 缺口 2 / 3 / 4 / 7）。
 *
 * <p>统一约定：身份不是权限，只是脚本执行与留痕信息。是否把「同一人的两个身份」当作同一参与人，
 * 由 {@link OperatorIdentityContext} 的匹配模式决定：
 * <ul>
 *     <li>{@link OperatorIdentityMatchMode#USER_ONLY}：按人匹配，同人换身份可以办理自己的待办，
 *     加签 / 减签也按人判定；</li>
 *     <li>{@link OperatorIdentityMatchMode#STRICT}：按 (人, 身份) 匹配，两个身份是独立参与人。</li>
 * </ul>
 *
 * <p>覆盖点：
 * <ol>
 *     <li>撤回 / 催办的身份归属校验（{@code FlowRevokeService} / {@code FlowUrgeService}）；</li>
 *     <li>加签同人异身份查重、减签身份维度（{@code AddAuditAction} / {@code ReduceAuditAction}）；</li>
 *     <li>转交 {@code forwardOperatorIdentity} 落库、同人换身份办理不记干预；</li>
 *     <li>{@code BaseAuditNode} 同人自动通过的身份过滤。</li>
 * </ol>
 */
class OperatorIdentityBoundaryTest {

    private static final long INITIATOR = 1;
    private static final long APPROVER = 2;
    private static final long SECOND_APPROVER = 3;

    private static final String DEPARTMENT_1 = "department1";
    private static final String DEPARTMENT_2 = "department2";

    private MyFlowServiceFactory factory;
    private final Map<String, Object> data = Map.of("name", "lorne");

    @BeforeEach
    void setUp() {
        factory = new MyFlowServiceFactory();
        factory.userGateway.save(new User(INITIATOR, "initiator"));
        factory.userGateway.save(new User(APPROVER, "approver"));
        factory.userGateway.save(new User(SECOND_APPROVER, "second"));
        GatewayContext.getInstance().setFlowOperatorGateway(factory.userGateway);
    }

    @AfterEach
    void tearDown() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.STRICT);
    }

    // ==================== 缺口 2：撤回 / 催办的身份归属 ====================

    /**
     * 测试目标：USER_ONLY 模式下，同一人换身份仍可撤回自己提交的记录。
     * 前置条件：发起人以 department1 发起并提交，流程停在审批节点待办。
     * 执行步骤：以 department2 身份撤回发起记录。
     * 期望断言：不抛异常，发起记录回到待办，审批待办被撤销。
     */
    @Test
    void should_allow_revoke_with_other_identity_in_user_only_mode() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        Workflow workflow = saveFlow("identity-revoke-user-only", APPROVER);
        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        assertDoesNotThrow(() -> factory.flowService.revoke(
                new FlowRevokeRequest(startRecordId, INITIATOR, DEPARTMENT_2)));

        assertTrue(factory.flowRecordRepository.get(startRecordId).isTodo(), "撤回后发起记录应回到待办");
        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(APPROVER).size(),
                "审批待办应被撤销");
    }

    /**
     * 测试目标：STRICT 模式下，同一人换身份不能撤回记录（身份是独立参与人）。
     * 前置条件：发起人以 department1 发起并提交。
     * 执行步骤：以 department2 身份撤回发起记录。
     * 期望断言：抛出状态异常，记录仍为已办。
     */
    @Test
    void should_reject_revoke_with_other_identity_in_strict_mode() {
        Workflow workflow = saveFlow("identity-revoke-strict", APPROVER);
        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        assertThrows(FlowStateException.class, () -> factory.flowService.revoke(
                new FlowRevokeRequest(startRecordId, INITIATOR, DEPARTMENT_2)));
        assertFalse(factory.flowRecordRepository.get(startRecordId).isTodo(), "拒绝撤回时记录保持已办");
    }

    /**
     * 测试目标：USER_ONLY 模式下，同一人换身份仍可催办自己提交的记录。
     * 前置条件：发起人以 department1 发起并提交。
     * 执行步骤：以 department2 身份催办。
     * 期望断言：不抛异常。
     */
    @Test
    void should_allow_urge_with_other_identity_in_user_only_mode() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        Workflow workflow = saveFlow("identity-urge-user-only", APPROVER);
        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        assertDoesNotThrow(() -> factory.flowService.urge(
                new FlowUrgeRequest(startRecordId, INITIATOR, DEPARTMENT_2)));
    }

    /**
     * 测试目标：STRICT 模式下，同一人换身份不能催办记录。
     * 前置条件：发起人以 department1 发起并提交。
     * 执行步骤：以 department2 身份催办。
     * 期望断言：抛出状态异常。
     */
    @Test
    void should_reject_urge_with_other_identity_in_strict_mode() {
        Workflow workflow = saveFlow("identity-urge-strict", APPROVER);
        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        assertThrows(FlowStateException.class, () -> factory.flowService.urge(
                new FlowUrgeRequest(startRecordId, INITIATOR, DEPARTMENT_2)));
    }

    // ==================== 缺口 3：加签 / 减签的身份维度 ====================

    /**
     * 测试目标：USER_ONLY 模式下，为「同一人」加签会被拒绝（该人已在节点待办队列中）。
     * 前置条件：审批记录归属 approver + department1；网关回退为默认身份，加签目标解析为 (approver, 默认身份)。
     * 执行步骤：以 department1 身份对当前记录加签，目标为同一人。
     * 期望断言：抛出执行异常，节点记录数不变。
     */
    @Test
    void should_reject_add_audit_for_same_user_in_user_only_mode() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        prepareApprovalRecordWithIdentity("identity-add-audit-user-only");
        FlowRecord approvalRecord = currentApprovalRecord();

        assertThrows(FlowExecutionException.class, () -> addAudit(APPROVER, DEPARTMENT_1, APPROVER));
        assertEquals(1, recordsOfNode(approvalRecord).size(), "拒绝加签时不应新增记录");
    }

    /**
     * 测试目标：STRICT 模式下，加签目标携带默认身份时与 (approver, department1) 不是同一参与人，允许加签。
     * 前置条件：审批记录归属 approver + department1；网关回退为默认身份。
     * 执行步骤：以 department1 身份加签同一人员（默认身份）。
     * 期望断言：不抛异常，节点上新增一条该人员的记录。
     */
    @Test
    void should_allow_add_audit_for_same_user_with_other_identity_in_strict_mode() {
        prepareApprovalRecordWithIdentity("identity-add-audit-strict");
        FlowRecord approvalRecord = currentApprovalRecord();

        assertDoesNotThrow(() -> addAudit(APPROVER, DEPARTMENT_1, APPROVER));
        assertEquals(2, recordsOfNode(approvalRecord).size(), "STRICT 下另一身份应视为独立参与人");
    }

    /**
     * 测试目标：USER_ONLY 模式下，减签按「人」生效，可以撤下同一人员以另一身份持有的待办。
     * 前置条件：审批节点依次审批 b1(默认身份)、b2(department2)；网关中 b2 回退为默认身份。
     * 执行步骤：b1 以默认身份减签 b2（目标解析为默认身份）。
     * 期望断言：b2 的记录被撤销，b2 不再有待办。
     */
    @Test
    void should_reduce_pending_record_of_same_user_with_other_identity_in_user_only_mode() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        FlowRecord secondRecord = prepareSequenceApproval("identity-reduce-user-only");

        assertDoesNotThrow(() -> reduceAudit(APPROVER, SECOND_APPROVER));

        assertTrue(factory.flowRecordRepository.get(secondRecord.getId()).isRevoked(),
                "USER_ONLY 下应按人撤下该待办");
        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(SECOND_APPROVER).size());
    }

    /**
     * 测试目标：STRICT 模式下，减签目标身份不一致时视为目标不存在。
     * 前置条件：审批节点依次审批 b1(默认身份)、b2(department2)；网关中 b2 回退为默认身份。
     * 执行步骤：b1 减签 b2（目标解析为默认身份）。
     * 期望断言：抛出执行异常，b2 的记录保持待审批。
     */
    @Test
    void should_reject_reduce_when_target_identity_differs_in_strict_mode() {
        FlowRecord secondRecord = prepareSequenceApproval("identity-reduce-strict");

        assertThrows(FlowExecutionException.class, () -> reduceAudit(APPROVER, SECOND_APPROVER));

        assertTrue(factory.flowRecordRepository.get(secondRecord.getId()).isPendingApproval(),
                "STRICT 下身份不一致不应命中目标记录");
    }

    // ==================== 缺口 4：转交身份落库 / 同人换身份不算干预 ====================

    /**
     * 测试目标：转交后新记录的操作人身份记录被转交人的身份。
     * 前置条件：网关中 second 携带 department2 身份，审批记录归属 approver。
     * 执行步骤：approver 将待办转交给 second。
     * 期望断言：新记录的操作人身份为 department2。
     */
    @Test
    void should_record_forward_operator_identity_when_transfer_target_carries_identity() {
        factory.userGateway.save(User.withIdentity(SECOND_APPROVER, "second", DEPARTMENT_2));
        Workflow workflow = saveFlow("identity-transfer", APPROVER);
        long startRecordId = createFlow(workflow, "");
        submit(workflow, startRecordId, "");

        FlowRecord approvalRecord = currentApprovalRecord();
        transfer(approvalRecord, APPROVER, SECOND_APPROVER);

        FlowRecord transferred = factory.flowRecordRepository.findTodoByOperator(SECOND_APPROVER).get(0);
        assertEquals(DEPARTMENT_2, transferred.getCurrentOperatorIdentity(), "新记录操作人应携带目标身份");
    }

    /**
     * 测试目标：人员存在转交链时，新记录落库被转交人（源操作人）的身份。
     * 前置条件：approver 携带 department1 身份并把待办转交给 second(department2)。
     * 执行步骤：发起并提交，使审批节点按转交链生成记录。
     * 期望断言：记录归属 second(department2)，转交人字段为 approver + department1。
     */
    @Test
    void should_record_forward_operator_identity_from_forward_chain() {
        factory.userGateway.save(new ForwardingUser(APPROVER, "approver", DEPARTMENT_1,
                User.withIdentity(SECOND_APPROVER, "second", DEPARTMENT_2)));
        Workflow workflow = saveFlow("identity-forward-chain", APPROVER);
        long startRecordId = createFlow(workflow, "");
        submit(workflow, startRecordId, "");

        FlowRecord forwarded = todoRecordOf(SECOND_APPROVER);
        assertEquals(DEPARTMENT_2, forwarded.getCurrentOperatorIdentity(), "转交链末端操作人身份应落库");
        assertEquals(APPROVER, forwarded.getForwardOperatorId());
        assertEquals(DEPARTMENT_1, forwarded.getForwardOperatorIdentity(), "被转交人身份应落库");
    }

    /**
     * 测试目标：USER_ONLY 模式下，同一人换身份办理自己的记录不算流程干预，且操作身份被留痕。
     * 前置条件：发起人以 department1 发起，开始节点记录归属 (initiator, department1)。
     * 执行步骤：以 department2 身份提交开始节点记录。
     * 期望断言：不抛异常，干预人字段保持默认空串，流转出的记录提交人身份为 department2。
     */
    @Test
    void should_not_record_interfere_when_same_user_uses_other_identity() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        Workflow workflow = saveFlow("identity-interfere", APPROVER);
        long startRecordId = createFlow(workflow, DEPARTMENT_1);

        assertDoesNotThrow(() -> submit(workflow, startRecordId, DEPARTMENT_2));

        FlowRecord record = factory.flowRecordRepository.get(startRecordId);
        assertEquals(0, record.getInterferedOperatorId(), "同人换身份办理不应记为干预");
        assertEquals("", record.getInterferedOperatorIdentity(), "干预人身份应保持默认空串");
        assertEquals(DEPARTMENT_2, currentApprovalRecord().getSubmitOperatorIdentity(), "操作身份应留痕");
    }

    // ==================== 缺口 7：同人自动通过的身份过滤 ====================

    /**
     * 测试目标：USER_ONLY 模式下，提交人换身份后仍视为同人，审批节点自动通过。
     * 前置条件：审批节点唯一审批人为提交人本人（网关默认身份），开启相同人员自动审批；
     * 提交时声明 department1，使记录上的提交人身份与审批人身份不同。
     * 执行步骤：发起并提交到审批节点。
     * 期望断言：提交人不再有审批待办，流程直接流转到下游审批节点。
     */
    @Test
    void should_auto_pass_when_same_user_uses_other_identity_in_user_only_mode() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        Workflow workflow = saveAutoPassFlow("identity-auto-pass-user-only");
        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(INITIATOR).size(),
                "同人自动通过后提交人不应有审批待办");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(APPROVER).size(),
                "流程应直接流转到下游审批节点");
    }

    /**
     * 测试目标：STRICT 模式下，提交人与审批人身份不一致时不自动通过，仍生成审批待办。
     * 前置条件：审批节点唯一审批人为提交人本人（网关默认身份），开启相同人员自动审批；
     * 提交时声明 department1。
     * 执行步骤：发起并提交到审批节点。
     * 期望断言：提交人以默认身份获得一条审批待办，流程未向下流转。
     */
    @Test
    void should_not_auto_pass_when_same_user_uses_other_identity_in_strict_mode() {
        Workflow workflow = saveAutoPassFlow("identity-auto-pass-strict");
        long startRecordId = createFlow(workflow, DEPARTMENT_1);
        submit(workflow, startRecordId, DEPARTMENT_1);

        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(INITIATOR).size(),
                "STRICT 下身份不一致不应自动通过");
        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(APPROVER).size(),
                "流程不应流转到下游审批节点");
    }

    // ==================== 流程构建 ====================

    /**
     * 构建 Start(可撤回) -> Approval(指定审批人，多人为依次审批) -> End 的流程。
     */
    private Workflow saveFlow(String code, long... approverIds) {
        StartNode startNode = startNode(code);
        NodeStrategyBuilder builder = NodeStrategyBuilder.builder()
                .addStrategy(fieldPermission(code))
                .addStrategy(new OperatorLoadStrategy(FlowGroovyScriptFactory
                        .createOperatorLoadScript("def run(request){return [" + joinIds(approverIds) + "]}")
                        .getKey()));
        if (approverIds.length > 1) {
            builder.addStrategy(new MultiOperatorAuditStrategy(MultiOperatorAuditStrategy.Type.SEQUENCE, 0f));
        }
        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("审批")
                .strategies(builder.build())
                .build();
        Workflow workflow = WorkflowBuilder.builder()
                .title("身份边界流程")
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
     * 构建 Start -> Approval(提交人本人, 相同人员自动审批) -> Approval(下游审批人) -> End 的流程。
     */
    private Workflow saveAutoPassFlow(String code) {
        StartNode startNode = startNode(code);
        ApprovalNode selfNode = ApprovalNode.builder()
                .name("同人审批")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(fieldPermission(code))
                        .addStrategy(new OperatorLoadStrategy(FlowGroovyScriptFactory
                                .createOperatorLoadScript("def run(request){return [" + INITIATOR + "]}")
                                .getKey()))
                        .addStrategy(new SameOperatorAuditStrategy(SameOperatorAuditStrategy.Type.AUTO_PASS))
                        .build())
                .build();
        ApprovalNode nextNode = ApprovalNode.builder()
                .name("下游审批")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(fieldPermission(code))
                        .addStrategy(new OperatorLoadStrategy(FlowGroovyScriptFactory
                                .createOperatorLoadScript("def run(request){return [" + APPROVER + "]}")
                                .getKey()))
                        .build())
                .build();
        Workflow workflow = WorkflowBuilder.builder()
                .title("同人自动通过流程")
                .code(code)
                .createdOperator(new User(INITIATOR, "initiator"))
                .form(form(code))
                .addNode(startNode)
                .addNode(selfNode)
                .addNode(nextNode)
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

    private FlowForm form(String code) {
        return FlowFormBuilder.builder()
                .name("身份边界流程")
                .code(code)
                .addField("请假人", "name", DataType.STRING)
                .build();
    }

    private FormFieldPermissionStrategy fieldPermission(String code) {
        return new FormFieldPermissionStrategy(FormFieldPermissionsBuilder.builder()
                .addPermission(code, "name", PermissionType.WRITE)
                .build());
    }

    private String joinIds(long... ids) {
        StringBuilder builder = new StringBuilder();
        for (long id : ids) {
            if (!builder.isEmpty()) {
                builder.append(',');
            }
            builder.append(id);
        }
        return builder.toString();
    }

    // ==================== 场景准备 ====================

    /**
     * 让审批记录归属 {@code (approver, department1)}，随后把网关中的 approver 回退为默认身份，
     * 使加签 / 减签目标解析为 {@code (approver, 默认身份)}——即「记录上的身份与网关默认身份不同」。
     */
    private void prepareApprovalRecordWithIdentity(String code) {
        factory.userGateway.save(User.withIdentity(APPROVER, "approver", DEPARTMENT_1));
        Workflow workflow = saveFlow(code, APPROVER);
        long startRecordId = createFlow(workflow, "");
        submit(workflow, startRecordId, "");
        assertEquals(DEPARTMENT_1, currentApprovalRecord().getCurrentOperatorIdentity(),
                "审批记录应携带 department1 身份");
        // 网关回退：后续动作的目标人员按默认身份解析
        factory.userGateway.save(new User(APPROVER, "approver"));
    }

    /**
     * 构建依次审批流程并推进到审批节点：b1 为默认身份、b2 携带 department2，
     * 随后把网关中的 b2 回退为默认身份；返回 b2 的待审批记录。
     */
    private FlowRecord prepareSequenceApproval(String code) {
        factory.userGateway.save(User.withIdentity(SECOND_APPROVER, "second", DEPARTMENT_2));
        Workflow workflow = saveFlow(code, APPROVER, SECOND_APPROVER);
        long startRecordId = createFlow(workflow, "");
        submit(workflow, startRecordId, "");

        FlowRecord secondRecord = pendingRecordOf(SECOND_APPROVER);
        assertEquals(DEPARTMENT_2, secondRecord.getCurrentOperatorIdentity(),
                "b2 的记录应携带 department2 身份");
        // 网关回退：减签目标按默认身份解析
        factory.userGateway.save(new User(SECOND_APPROVER, "second"));
        return secondRecord;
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

    private void addAudit(long operatorId, String operatorIdentity, long targetOperatorId) {
        FlowRecord record = todoRecordOf(operatorId);
        FlowAdviceBody advice = new FlowAdviceBody(
                actionOf(record, ActionType.ADD_AUDIT).id(), "加签", operatorId);
        advice.setOperatorIdentity(operatorIdentity);
        advice.setForwardOperatorIds(List.of(targetOperatorId));
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(record.getId());
        request.setAdvice(advice);
        factory.flowService.action(request);
    }

    private void reduceAudit(long operatorId, long targetOperatorId) {
        FlowRecord record = todoRecordOf(operatorId);
        FlowAdviceBody advice = new FlowAdviceBody(
                actionOf(record, ActionType.REDUCE_AUDIT).id(), "减签", operatorId);
        advice.setForwardOperatorIds(List.of(targetOperatorId));
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(record.getId());
        request.setAdvice(advice);
        factory.flowService.action(request);
    }

    private void transfer(FlowRecord record, long operatorId, long targetOperatorId) {
        FlowAdviceBody advice = new FlowAdviceBody(
                actionOf(record, ActionType.TRANSFER).id(), "转交", operatorId);
        advice.setForwardOperatorIds(List.of(targetOperatorId));
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(record.getId());
        request.setAdvice(advice);
        factory.flowService.action(request);
    }

    // ==================== 断言 / 查询助手 ====================

    private IFlowAction startAction(Workflow workflow) {
        return workflow.getStartNode().actionManager().getActions().get(0);
    }

    private IFlowAction actionOf(FlowRecord record, ActionType type) {
        IFlowAction action = workflowOf(record).getFlowNode(record.getNodeId())
                .actionManager().getActionByType(type.name());
        assertTrue(action != null, "节点缺少动作：" + type);
        return action;
    }

    private Workflow workflowOf(FlowRecord record) {
        return factory.workflowService.getWorkflowRuntime(record.getWorkRuntimeId()).toWorkflow();
    }

    private FlowRecord todoRecordOf(long operatorId) {
        List<FlowRecord> records = factory.flowRecordRepository.findTodoByOperator(operatorId);
        assertEquals(1, records.size(), "操作人应有且仅有一条待办");
        return records.get(0);
    }

    /**
     * 当前审批节点上 approver 的待办记录。
     */
    private FlowRecord currentApprovalRecord() {
        return todoRecordOf(APPROVER);
    }

    /**
     * 指定人员在当前流程实例中的待审批记录（含顺序审批里尚未激活的隐藏记录）。
     */
    private FlowRecord pendingRecordOf(long operatorId) {
        FlowRecord current = todoRecordOf(APPROVER);
        return factory.flowRecordRepository.findCurrentNodeRecords(current.getFromId(), current.getNodeId())
                .stream()
                .filter(FlowRecord::isPendingApproval)
                .filter(record -> record.getCurrentOperatorId() == operatorId)
                .findFirst().orElseThrow();
    }

    /**
     * 同一节点实例上的全部记录（含顺序审批里尚未激活的隐藏记录）。
     */
    private List<FlowRecord> recordsOfNode(FlowRecord anyRecord) {
        return factory.flowRecordRepository.findCurrentNodeRecords(anyRecord.getFromId(), anyRecord.getNodeId());
    }

    /**
     * 携带转交链的人员：源操作人以指定身份存在，且把待办转交给 {@code forwardOperator}。
     */
    private static final class ForwardingUser extends User {

        private ForwardingUser(long userId, String name, String identity, User forwardOperator) {
            super(userId, name, false, forwardOperator, identity);
        }
    }
}
