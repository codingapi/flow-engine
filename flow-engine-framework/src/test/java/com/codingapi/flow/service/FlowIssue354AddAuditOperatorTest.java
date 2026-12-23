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
import com.codingapi.flow.strategy.node.MultiOperatorAuditStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * issue #354：加签生成的新审批记录，操作人账号、姓名、身份三项都必须是被加签人。
 *
 * <p>覆盖场景：
 * <ul>
 *     <li>依次审批节点固定操作人 A，加签 B：新记录三项均为 B；A 通过后 B 的待办显示 B 的姓名与身份；</li>
 *     <li>非依次审批节点加签：新记录三项均为 B，且立即生成 B 的待办；</li>
 *     <li>一次加签多人：每个被加签人对应一条新记录，操作人三项各自正确；</li>
 *     <li>节点配置多位操作人：加签只按被加签人生成记录，不随节点操作人数量倍增。</li>
 * </ul>
 */
class FlowIssue354AddAuditOperatorTest {

    private static final long INITIATOR = 1L;
    private static final long APPROVER_A = 2L;
    private static final long ADDED_B = 3L;
    private static final long ADDED_C = 4L;
    private static final long APPROVER_D = 5L;

    private static final String NAME_A = "审批人A";
    private static final String NAME_B = "被加签人B";
    private static final String NAME_C = "被加签人C";
    private static final String NAME_D = "审批人D";

    private static final String IDENTITY_A = "deptA";
    private static final String IDENTITY_B = "deptB";
    private static final String IDENTITY_C = "deptC";
    private static final String IDENTITY_D = "deptD";

    private final MyFlowServiceFactory factory = new MyFlowServiceFactory();
    private final Map<String, Object> data = Map.of("name", "lorne");

    private User initiator;
    private User approverA;
    private User addedB;
    private User addedC;
    private User approverD;

    @BeforeEach
    void setUp() {
        initiator = new User(INITIATOR, "发起人");
        approverA = User.withIdentity(APPROVER_A, NAME_A, IDENTITY_A);
        addedB = User.withIdentity(ADDED_B, NAME_B, IDENTITY_B);
        addedC = User.withIdentity(ADDED_C, NAME_C, IDENTITY_C);
        approverD = User.withIdentity(APPROVER_D, NAME_D, IDENTITY_D);
        for (User user : List.of(initiator, approverA, addedB, addedC, approverD)) {
            factory.userGateway.save(user);
        }
        GatewayContext.getInstance().setFlowOperatorGateway(factory.userGateway);
    }

    /**
     * 测试目标：依次审批节点固定操作人 A，加签 B。
     * 前置条件：A、B 的姓名与身份均不同；节点为依次审批，操作人仅 A。
     * 执行步骤：A 加签 B；随后 A 通过。
     * 期望断言：加签生成的新记录三项均为 B 且隐藏；A 通过后 B 的待办三项均为 B；原 A 记录不变。
     */
    @Test
    void sequenceAddAudit_shouldWriteAddedOperatorAccountNameAndIdentity() {
        Workflow workflow = saveWorkflow("issue354-sequence",
                MultiOperatorAuditStrategy.Type.SEQUENCE, List.of(APPROVER_A));
        FlowRecord aRecord = createAtApprovalNode(workflow);
        RecordSnapshot originalSnapshot = snapshot(aRecord);

        addAudit(workflow, aRecord, approverA, ADDED_B);

        List<FlowRecord> nodeRecords = nodeRecordsOf(aRecord);
        assertEquals(2, nodeRecords.size(), "加签 B 后节点应只有 A、B 两条记录");
        FlowRecord bPendingRecord = nodeRecords.stream()
                .filter(record -> record.getId() != aRecord.getId())
                .findFirst()
                .orElseThrow();
        assertRecordOperator(bPendingRecord, addedB);
        assertTrue(bPendingRecord.isHidden(), "依次审批下 B 的记录在 A 通过前应隐藏");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(APPROVER_A).size(),
                "加签后 A 的原待办应保留");
        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(ADDED_B).size(),
                "依次审批下 A 通过前 B 不应有待办");
        assertOriginalUnchanged(factory.flowRecordRepository.get(aRecord.getId()), originalSnapshot);

        pass(workflow, aRecord, approverA);

        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(APPROVER_A).size(),
                "A 通过后原待办应办结");
        List<FlowRecord> bTodo = factory.flowRecordRepository.findTodoByOperator(ADDED_B);
        assertEquals(1, bTodo.size(), "A 通过后 B 应出现一条待办");
        assertRecordOperator(bTodo.get(0), addedB);
        assertEquals(bPendingRecord.getId(), bTodo.get(0).getId(), "B 的待办应是加签生成的新记录");

        pass(workflow, bTodo.get(0), addedB);
        assertEquals(0, factory.flowRecordRepository.findTodoByOperator(ADDED_B).size(),
                "B 通过后待办应办结");
        assertTrue(factory.flowRecordRepository.findProcessRecords(aRecord.getProcessId()).stream()
                .allMatch(FlowRecord::isFinish), "A、B 均通过后流程应结束");
    }

    /**
     * 测试目标：非依次审批节点固定操作人 A，加签 B。
     * 前置条件：节点为并签（MERGE），操作人仅 A。
     * 执行步骤：A 加签 B。
     * 期望断言：新记录三项均为 B、立即可见，B 立即有待办；A 原记录与待办不变。
     */
    @Test
    void nonSequenceAddAudit_shouldWriteAddedOperatorAccountNameAndIdentity() {
        Workflow workflow = saveWorkflow("issue354-merge",
                MultiOperatorAuditStrategy.Type.MERGE, List.of(APPROVER_A));
        FlowRecord aRecord = createAtApprovalNode(workflow);
        RecordSnapshot originalSnapshot = snapshot(aRecord);

        addAudit(workflow, aRecord, approverA, ADDED_B);

        List<FlowRecord> nodeRecords = nodeRecordsOf(aRecord);
        assertEquals(2, nodeRecords.size(), "加签 B 后节点应只有 A、B 两条记录");
        FlowRecord bRecord = nodeRecords.stream()
                .filter(record -> record.getId() != aRecord.getId())
                .findFirst()
                .orElseThrow();
        assertRecordOperator(bRecord, addedB);
        assertFalse(bRecord.isHidden(), "非依次审批下 B 的记录应立即可见");
        List<FlowRecord> bTodo = factory.flowRecordRepository.findTodoByOperator(ADDED_B);
        assertEquals(1, bTodo.size(), "非依次审批下 B 应立即有一条待办");
        assertRecordOperator(bTodo.get(0), addedB);
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(APPROVER_A).size(),
                "加签后 A 的原待办应保留");
        assertOriginalUnchanged(factory.flowRecordRepository.get(aRecord.getId()), originalSnapshot);
    }

    /**
     * 测试目标：一次加签多人。
     * 前置条件：节点为并签（MERGE），操作人仅 A。
     * 执行步骤：A 一次加签 B、C。
     * 期望断言：节点新增两条记录，B、C 各自一条，三项分别对应本人，待办各一条。
     */
    @Test
    void addAuditMultipleOperators_shouldCreateOneRecordPerAddedOperator() {
        Workflow workflow = saveWorkflow("issue354-multi-add",
                MultiOperatorAuditStrategy.Type.MERGE, List.of(APPROVER_A));
        FlowRecord aRecord = createAtApprovalNode(workflow);

        addAudit(workflow, aRecord, approverA, ADDED_B, ADDED_C);

        List<FlowRecord> addedRecords = nodeRecordsOf(aRecord).stream()
                .filter(record -> record.getId() != aRecord.getId())
                .toList();
        assertEquals(2, addedRecords.size(), "一次加签 B、C 应生成两条新记录");
        assertEquals(Set.of(ADDED_B, ADDED_C),
                addedRecords.stream().map(FlowRecord::getCurrentOperatorId).collect(Collectors.toSet()),
                "新记录应分别归属 B 与 C");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(ADDED_B).size(), "B 应有一条待办");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(ADDED_C).size(), "C 应有一条待办");
        assertRecordOperator(recordOfOperator(addedRecords, ADDED_B), addedB);
        assertRecordOperator(recordOfOperator(addedRecords, ADDED_C), addedC);
    }

    /**
     * 测试目标：节点配置多位操作人时加签单人。
     * 前置条件：节点为并签（MERGE），操作人为 A、D；当前 A 办理。
     * 执行步骤：A 加签 B。
     * 期望断言：只为 B 生成一条新记录，三项均为 B，B 只有一条待办；A、D 原记录及待办不变。
     */
    @Test
    void addAuditOnNodeWithMultipleOperators_shouldCreateOnlyOneRecordPerAddedOperator() {
        Workflow workflow = saveWorkflow("issue354-multi-node-one",
                MultiOperatorAuditStrategy.Type.MERGE, List.of(APPROVER_A, APPROVER_D));
        FlowRecord aRecord = createAtApprovalNode(workflow);
        List<Long> originalRecordIds = nodeRecordsOf(aRecord).stream().map(FlowRecord::getId).toList();
        assertEquals(2, originalRecordIds.size(), "节点初始应有 A、D 两条记录");

        addAudit(workflow, aRecord, approverA, ADDED_B);

        List<FlowRecord> addedRecords = nodeRecordsOf(aRecord).stream()
                .filter(record -> !originalRecordIds.contains(record.getId()))
                .toList();
        assertEquals(1, addedRecords.size(), "加签一个 B 只应生成一条新记录，不应随节点操作人数倍增");
        assertRecordOperator(addedRecords.get(0), addedB);
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(ADDED_B).size(),
                "B 应只有一条待办");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(APPROVER_A).size(),
                "A 的原待办应保留");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(APPROVER_D).size(),
                "D 的原待办应保留");
    }

    /**
     * 测试目标：节点配置多位操作人时一次加签多人。
     * 前置条件：节点为并签（MERGE），操作人为 A、D；当前 A 办理。
     * 执行步骤：A 一次加签 B、C。
     * 期望断言：只为 B、C 各生成一条新记录（共两条），三项分别对应本人，各一条待办。
     */
    @Test
    void addAuditMultipleOperatorsOnNodeWithMultipleOperators_shouldCreateOneRecordPerAddedOperator() {
        Workflow workflow = saveWorkflow("issue354-multi-node-multi",
                MultiOperatorAuditStrategy.Type.MERGE, List.of(APPROVER_A, APPROVER_D));
        FlowRecord aRecord = createAtApprovalNode(workflow);
        List<Long> originalRecordIds = nodeRecordsOf(aRecord).stream().map(FlowRecord::getId).toList();

        addAudit(workflow, aRecord, approverA, ADDED_B, ADDED_C);

        List<FlowRecord> addedRecords = nodeRecordsOf(aRecord).stream()
                .filter(record -> !originalRecordIds.contains(record.getId()))
                .toList();
        assertEquals(2, addedRecords.size(), "一次加签 B、C 应各生成一条记录，共两条");
        assertEquals(Set.of(ADDED_B, ADDED_C),
                addedRecords.stream().map(FlowRecord::getCurrentOperatorId).collect(Collectors.toSet()),
                "新记录应分别归属 B 与 C");
        assertRecordOperator(recordOfOperator(addedRecords, ADDED_B), addedB);
        assertRecordOperator(recordOfOperator(addedRecords, ADDED_C), addedC);
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(ADDED_B).size(), "B 应有一条待办");
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(ADDED_C).size(), "C 应有一条待办");
    }

    // ------------------------------------------------------------------
    // 辅助方法
    // ------------------------------------------------------------------

    private Workflow saveWorkflow(String code, MultiOperatorAuditStrategy.Type auditType, List<Long> operatorIds) {
        FlowForm form = FlowFormBuilder.builder()
                .name("加签操作人测试")
                .code(code)
                .addField("name", "name", DataType.STRING)
                .build();

        StartNode startNode = StartNode.builder()
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(perm(code))
                        .build())
                .actions(ActionBuilder.builder()
                        .addAction(CustomAction.defaultAction())
                        .build())
                .build();

        String operatorScript = "def run(request){return ["
                + operatorIds.stream().map(String::valueOf).collect(Collectors.joining(",")) + "]}";
        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("审批节点")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(perm(code))
                        .addStrategy(new OperatorLoadStrategy(
                                FlowGroovyScriptFactory.createOperatorLoadScript(operatorScript).getKey()))
                        .addStrategy(new MultiOperatorAuditStrategy(auditType, 1f))
                        .build())
                .build();
        EndNode endNode = EndNode.builder().name("结束").build();

        Workflow workflow = WorkflowBuilder.builder()
                .title("加签操作人测试")
                .code(code)
                .createdOperator(initiator)
                .form(form)
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(endNode)
                .build();
        factory.workflowService.saveWorkflow(workflow);
        return workflow;
    }

    private FormFieldPermissionStrategy perm(String code) {
        return new FormFieldPermissionStrategy(FormFieldPermissionsBuilder.builder()
                .addPermission(code, "name", PermissionType.WRITE)
                .build());
    }

    private FlowRecord createAtApprovalNode(Workflow workflow) {
        StartNode startNode = (StartNode) workflow.getStartNode();
        IFlowAction startAction = startNode.actionManager().getActions().get(0);
        FlowCreateRequest createRequest = new FlowCreateRequest();
        createRequest.setWorkCode(workflow.getCode());
        createRequest.setFormData(data);
        createRequest.setActionId(startAction.id());
        createRequest.setOperatorId(INITIATOR);
        factory.flowService.create(createRequest);

        FlowRecord startRecord = factory.flowRecordRepository.findTodoByOperator(INITIATOR).stream()
                .filter(record -> startNode.getId().equals(record.getNodeId()))
                .findFirst()
                .orElseThrow();
        pass(workflow, startRecord, initiator);

        List<FlowRecord> aTodos = factory.flowRecordRepository.findTodoByOperator(APPROVER_A);
        assertEquals(1, aTodos.size(), "流转到审批节点后 A 应有一条待办");
        return aTodos.get(0);
    }

    private void addAudit(Workflow workflow, FlowRecord record, User operator, long... targetOperatorIds) {
        FlowAdviceBody advice = new FlowAdviceBody(actionOf(workflow, record, ActionType.ADD_AUDIT).id(),
                "加签", operator.getUserId());
        advice.setOperatorIdentity(operator.getIdentity());
        advice.setForwardOperatorIds(Arrays.stream(targetOperatorIds).boxed().toList());
        submit(record, advice);
    }

    private void pass(Workflow workflow, FlowRecord record, User operator) {
        FlowAdviceBody advice = new FlowAdviceBody(actionOf(workflow, record, ActionType.PASS).id(),
                "同意", operator.getUserId());
        advice.setOperatorIdentity(operator.getIdentity());
        submit(record, advice);
    }

    private void submit(FlowRecord record, FlowAdviceBody advice) {
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(record.getId());
        request.setAdvice(advice);
        factory.flowService.action(request);
    }

    private IFlowAction actionOf(Workflow workflow, FlowRecord record, ActionType type) {
        IFlowNode node = workflow.getFlowNode(record.getNodeId());
        IFlowAction action = node.actionManager().getActionByType(type.name());
        assertTrue(action != null, "节点缺少动作：" + type);
        return action;
    }

    private List<FlowRecord> nodeRecordsOf(FlowRecord anyNodeRecord) {
        return factory.flowRecordRepository.findCurrentNodeRecords(
                anyNodeRecord.getFromId(), anyNodeRecord.getNodeId()).stream()
                .filter(record -> anyNodeRecord.getProcessId().equals(record.getProcessId()))
                .toList();
    }

    private FlowRecord recordOfOperator(List<FlowRecord> records, long operatorId) {
        return records.stream()
                .filter(record -> record.getCurrentOperatorId() == operatorId)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未找到操作人为 " + operatorId + " 的记录"));
    }

    private void assertRecordOperator(FlowRecord record, User operator) {
        assertEquals(operator.getUserId(), record.getCurrentOperatorId(),
                "操作人账号应为 " + operator.getName());
        assertEquals(operator.getName(), record.getCurrentOperatorName(),
                "操作人姓名应为 " + operator.getName());
        assertEquals(operator.getIdentity(), record.getCurrentOperatorIdentity(),
                "操作人身份应为 " + operator.getIdentity());
    }

    private RecordSnapshot snapshot(FlowRecord record) {
        return new RecordSnapshot(record.getId(), record.getCurrentOperatorId(),
                record.getCurrentOperatorName(), record.getCurrentOperatorIdentity(),
                record.getNodeOrder(), record.isHidden());
    }

    private void assertOriginalUnchanged(FlowRecord record, RecordSnapshot expected) {
        assertEquals(expected.id(), record.getId(), "原记录 id 不应变化");
        assertEquals(expected.operatorId(), record.getCurrentOperatorId(), "原记录操作人账号不应变化");
        assertEquals(expected.operatorName(), record.getCurrentOperatorName(), "原记录操作人姓名不应变化");
        assertEquals(expected.operatorIdentity(), record.getCurrentOperatorIdentity(), "原记录操作人身份不应变化");
        assertEquals(expected.nodeOrder(), record.getNodeOrder(), "原记录序号不应变化");
        assertEquals(expected.hidden(), record.isHidden(), "原记录隐藏状态不应变化");
        assertTrue(record.isTodo(), "原记录仍应为待办");
    }

    private record RecordSnapshot(long id, long operatorId, String operatorName, String operatorIdentity,
                                  int nodeOrder, boolean hidden) {
    }
}