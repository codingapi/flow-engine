package com.codingapi.flow.service;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.event.FlowEventPublisher;
import com.codingapi.flow.event.IFlowEvent;
import com.codingapi.flow.event.IFlowEventPublisher;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.ConditionBranchNode;
import com.codingapi.flow.node.nodes.ConditionElseBranchNode;
import com.codingapi.flow.node.nodes.ConditionNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.ManualBranchNode;
import com.codingapi.flow.node.nodes.ManualNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.pojo.body.FlowAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionPrecheckAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionPrecheckItem;
import com.codingapi.flow.pojo.request.FlowActionPrecheckRequest;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.pojo.response.ActionResponse;
import com.codingapi.flow.pojo.response.FlowActionPrecheckResult;
import com.codingapi.flow.pojo.response.NodeOption;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.strategy.node.RecordMergeStrategy;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * issue #343：合并审批 + 审批人设定（预检分组、一次/分组选人、一次提交）后端场景测试。
 *
 * <p>预检接口只读地回答「这一批待办按本次意见提交时，下游还需要为哪些审批人设定节点选人」，
 * 并与 {@code PassAction} 共用需求收集的唯一真源，保证预检结果与实际提交返回的
 * {@code OPERATOR_SELECT} 一致。
 */
class FlowIssue343ActionPrecheckTest {

    private MyFlowServiceFactory factory;

    @BeforeEach
    void setUp() {
        factory = new MyFlowServiceFactory();
    }

    /**
     * 场景：多条同签记录（同一节点、同一候选范围、同一人数上限）预检返回一致的需求，
     * 且实际提交 PassAction 仍按原逻辑提示选人并在选定后正常推进。
     */
    @Test
    void should_return_same_requirement_for_same_signature_records() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1 = new User(3, "c1");
        User c2 = new User(4, "c2");
        save(creator, boss, c1, c2);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3,4]}", 2);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord b1 = createAtBoss(workflow, creator, boss, data);
        FlowRecord b2 = createAtBoss(workflow, creator, boss, data);
        FlowRecord b3 = createAtBoss(workflow, creator, boss, data);

        FlowActionPrecheckRequest request = precheckRequest(
                precheckItem(b1, data, passAction(bNode), boss),
                precheckItem(b2, data, passAction(bNode), boss),
                precheckItem(b3, data, passAction(bNode), boss));

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(request);

        // then
        assertEquals(3, results.size());
        List<Long> expectedRecordIds = List.of(b1.getId(), b2.getId(), b3.getId());
        for (int i = 0; i < results.size(); i++) {
            FlowActionPrecheckResult result = results.get(i);
            assertEquals(expectedRecordIds.get(i), result.getRecordId());
            assertEquals(1, result.getOptions().size());
            NodeOption option = result.getOptions().get(0);
            assertOption(option, cNode.getId(), cNode.getName(), 2, 3L, 4L);
        }

        // 同一签名的各条结果完全一致（节点 id / 名称 / 类型 / 候选人员 / 人数上限）
        FlowActionPrecheckResult first = results.get(0);
        for (FlowActionPrecheckResult result : results) {
            assertEquals(signature(first.getOptions()), signature(result.getOptions()));
        }

        // 与 PassAction 实际返回的 OPERATOR_SELECT 一致
        ActionResponse response = submit(workflow, bNode, b1, boss, data, null, null);
        assertNotNull(response);
        assertEquals(ActionResponse.ResponseType.OPERATOR_SELECT, response.getResponseType());
        assertEquals(1, response.getOptions().size());
        assertOption(response.getOptions().get(0), cNode.getId(), cNode.getName(), 2, 3L, 4L);

        // 指定审批人后正常推进
        assertNull(submit(workflow, bNode, b1, boss, data, null,
                Map.of(cNode.getId(), List.of(c2.getUserId()))));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(c2.getUserId()).size());
    }

    /**
     * 场景：同一节点因表单数据不同返回不同候选范围，预检结果按记录各自计算，不共享同一份范围。
     */
    @Test
    void should_return_different_range_for_records_with_different_form_data() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1 = new User(3, "c1");
        User c2 = new User(4, "c2");
        save(creator, boss, c1, c2);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定",
                "def run(request){ if (request.getFormData().get('days') <= 3) { return [3] } else { return [4] } }", 2);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> shortLeave = data(1);
        Map<String, Object> longLeave = data(5);
        FlowRecord shortRecord = createAtBoss(workflow, creator, boss, shortLeave);
        FlowRecord longRecord = createAtBoss(workflow, creator, boss, longLeave);

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(shortRecord, shortLeave, passAction(bNode), boss),
                precheckItem(longRecord, longLeave, passAction(bNode), boss)));

        // then
        assertEquals(2, results.size());
        NodeOption shortOption = results.get(0).getOptions().get(0);
        NodeOption longOption = results.get(1).getOptions().get(0);
        assertEquals(cNode.getId(), shortOption.getId());
        assertEquals(cNode.getId(), longOption.getId());
        assertEquals(List.of(3L), operatorIds(shortOption));
        assertEquals(List.of(4L), operatorIds(longOption));
    }

    /**
     * 场景：空候选范围（不限范围）与有限候选范围视为不同签名，预检返回的 operators 分别为空与非空。
     */
    @Test
    void should_distinguish_empty_range_from_limited_range() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1 = new User(3, "c1");
        save(creator, boss, c1);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定",
                "def run(request){ if (request.getFormData().get('days') > 0) { return [3] } else { return [] } }", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> emptyDays = data(0);
        Map<String, Object> limitedDays = data(2);
        FlowRecord emptyRecord = createAtBoss(workflow, creator, boss, emptyDays);
        FlowRecord limitedRecord = createAtBoss(workflow, creator, boss, limitedDays);

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(emptyRecord, emptyDays, passAction(bNode), boss),
                precheckItem(limitedRecord, limitedDays, passAction(bNode), boss)));

        // then
        NodeOption emptyOption = results.get(0).getOptions().get(0);
        NodeOption limitedOption = results.get(1).getOptions().get(0);
        assertTrue(emptyOption.getOperators().isEmpty(), "空范围表示不限范围");
        assertEquals(List.of(3L), operatorIds(limitedOption));
        assertEquals(emptyOption.getId(), limitedOption.getId());
    }

    /**
     * 场景：下游节点为 SCRIPT 模式时预检返回空需求，实际提交也无需选人直接推进。
     */
    @Test
    void should_return_empty_requirement_for_script_mode() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1 = new User(3, "c1");
        save(creator, boss, c1);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approvalNode("C审批", "def run(request){return [3]}", false);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, passAction(bNode), boss)));

        // then
        assertEquals(1, results.size());
        assertEquals(bRecord.getId(), results.get(0).getRecordId());
        assertTrue(results.get(0).getOptions().isEmpty());

        // 实际提交不返回 OPERATOR_SELECT，直接推进到 C
        assertNull(submit(workflow, bNode, bRecord, boss, data, null, null));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(c1.getUserId()).size());
    }

    /**
     * 场景：混合批次（部分记录命中审批人设定、部分记录走无需选人的分支），
     * 预检只对需要的记录返回需求。
     */
    @Test
    void should_return_requirement_only_for_records_that_need_selection_in_mixed_batch() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1 = new User(3, "c1");
        User eUser = new User(4, "eUser");
        save(creator, boss, c1, eUser);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        ApprovalNode eNode = approvalNode("E审批", "def run(request){return [4]}", false);
        ConditionBranchNode c1Branch = ConditionBranchNode.builder()
                .name("需要选人分支")
                .conditionScript(FlowGroovyScriptFactory.createConditionScript(
                        "def run(request){return request.getFormData().get('days') <= 3}").getKey())
                .order(1)
                .blocks(cNode)
                .build();
        ConditionElseBranchNode elseBranch = ConditionElseBranchNode.builder()
                .name("无需选人分支")
                .order(2)
                .blocks(eNode)
                .build();
        ConditionNode conditionNode = ConditionNode.builder()
                .name("条件控制")
                .blocks(c1Branch, elseBranch)
                .build();
        Workflow workflow = workflow(creator, bNode, conditionNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> needSelectData = data(1);
        Map<String, Object> noSelectData = data(5);
        FlowRecord needSelectRecord = createAtBoss(workflow, creator, boss, needSelectData);
        FlowRecord noSelectRecord = createAtBoss(workflow, creator, boss, noSelectData);

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(needSelectRecord, needSelectData, passAction(bNode), boss),
                precheckItem(noSelectRecord, noSelectData, passAction(bNode), boss)));

        // then
        assertEquals(2, results.size());
        assertEquals(1, results.get(0).getOptions().size());
        assertEquals(cNode.getId(), results.get(0).getOptions().get(0).getId());
        assertTrue(results.get(1).getOptions().isEmpty(), "命中无需选人的分支时预检结果为空");

        // 无需选人的记录可直接提交推进
        assertNull(submit(workflow, bNode, noSelectRecord, boss, noSelectData, null, null));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(eUser.getUserId()).size());
        // 需要选人的记录仍保持待办
        assertTrue(factory.flowRecordRepository.get(needSelectRecord.getId()).isTodo());
    }

    /**
     * 场景：条件分支命中不同的下游审批人设定节点时，预检按记录数据返回各自命中节点。
     */
    @Test
    void should_respect_condition_branch_difference() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1User = new User(3, "c1User");
        User c2User = new User(4, "c2User");
        save(creator, boss, c1User, c2User);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode d1Node = approverSelectNode("D1审批人设定", "def run(request){return [3]}", 1);
        ApprovalNode d2Node = approverSelectNode("D2审批人设定", "def run(request){return [4]}", 1);
        ConditionBranchNode c1Branch = ConditionBranchNode.builder()
                .name("D1分支")
                .conditionScript(FlowGroovyScriptFactory.createConditionScript(
                        "def run(request){return request.getFormData().get('days') <= 3}").getKey())
                .order(1)
                .blocks(d1Node)
                .build();
        ConditionElseBranchNode elseBranch = ConditionElseBranchNode.builder()
                .name("else分支")
                .order(2)
                .blocks(d2Node)
                .build();
        ConditionNode conditionNode = ConditionNode.builder()
                .name("条件控制")
                .blocks(c1Branch, elseBranch)
                .build();
        Workflow workflow = workflow(creator, bNode, conditionNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data1 = data(1);
        Map<String, Object> data2 = data(5);
        FlowRecord record1 = createAtBoss(workflow, creator, boss, data1);
        FlowRecord record2 = createAtBoss(workflow, creator, boss, data2);

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(record1, data1, passAction(bNode), boss),
                precheckItem(record2, data2, passAction(bNode), boss)));

        // then
        assertEquals(1, results.get(0).getOptions().size());
        assertEquals(d1Node.getId(), results.get(0).getOptions().get(0).getId());
        assertEquals(1, results.get(1).getOptions().size());
        assertEquals(d2Node.getId(), results.get(1).getOptions().get(0).getId());
    }

    /**
     * 场景：人工节点分支不同（manualNodeId 不同）时，预检结果只包含所选分支内的审批人设定节点。
     */
    @Test
    void should_respect_manual_branch_selection() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1User = new User(3, "c1User");
        User c2User = new User(4, "c2User");
        save(creator, boss, c1User, c2User);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode c1Node = approverSelectNode("C1审批人设定", "def run(request){return [3]}", 1);
        ApprovalNode c2Node = approverSelectNode("C2审批人设定", "def run(request){return [4]}", 1);
        ManualBranchNode c1Branch = ManualBranchNode.builder()
                .name("C1分支")
                .blocks(c1Node)
                .order(1)
                .build();
        ManualBranchNode c2Branch = ManualBranchNode.builder()
                .name("C2分支")
                .blocks(c2Node)
                .order(2)
                .build();
        ManualNode manualNode = ManualNode.builder()
                .name("B人工节点")
                .blocks(c1Branch, c2Branch)
                .build();
        Workflow workflow = workflow(creator, bNode, manualNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        FlowActionPrecheckItem c1Item = precheckItem(bRecord, data, passAction(bNode), boss);
        c1Item.getAdvice().setManualNodeId(c1Branch.getId());
        FlowActionPrecheckItem c2Item = precheckItem(bRecord, data, passAction(bNode), boss);
        c2Item.getAdvice().setManualNodeId(c2Branch.getId());

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(c1Item, c2Item));

        // then
        assertEquals(1, results.get(0).getOptions().size());
        assertEquals(c1Node.getId(), results.get(0).getOptions().get(0).getId());
        assertEquals(1, results.get(1).getOptions().size());
        assertEquals(c2Node.getId(), results.get(1).getOptions().get(0).getId());
    }

    /**
     * 场景：下游为人工节点且本次未指定 manualNodeId 时，预检与 PassAction 一致地返回
     * 「第一步需人工选择分支」信号，不把各人工分支里的审批人设定节点误报为选人需求。
     */
    @Test
    void should_report_manual_node_select_required_when_manual_node_not_selected() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1User = new User(3, "c1User");
        User c2User = new User(4, "c2User");
        save(creator, boss, c1User, c2User);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode c1Node = approverSelectNode("C1审批人设定", "def run(request){return [3]}", 1);
        ApprovalNode c2Node = approverSelectNode("C2审批人设定", "def run(request){return [4]}", 1);
        ManualBranchNode c1Branch = ManualBranchNode.builder()
                .name("C1分支")
                .blocks(c1Node)
                .order(1)
                .build();
        ManualBranchNode c2Branch = ManualBranchNode.builder()
                .name("C2分支")
                .blocks(c2Node)
                .order(2)
                .build();
        ManualNode manualNode = ManualNode.builder()
                .name("B人工节点")
                .blocks(c1Branch, c2Branch)
                .build();
        Workflow workflow = workflow(creator, bNode, manualNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        // when：预检不指定 manualNodeId
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, passAction(bNode), boss)));

        // then：明确标记需先人工选择分支，options 不含各分支内的审批人设定节点
        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertTrue(result.isManualNodeSelectRequired());
        assertTrue(result.getOptions().isEmpty());
        assertEquals(2, result.getManualNodeOptions().size());

        // 与 PassAction 实际返回的 MANUAL_NODE_SELECT 选项一致
        ActionResponse response = submit(workflow, bNode, bRecord, boss, data, null, null);
        assertNotNull(response);
        assertEquals(ActionResponse.ResponseType.MANUAL_NODE_SELECT, response.getResponseType());
        assertEquals(result.getManualNodeOptions().size(), response.getOptions().size());
        for (int i = 0; i < result.getManualNodeOptions().size(); i++) {
            NodeOption precheckOption = result.getManualNodeOptions().get(i);
            NodeOption actionOption = response.getOptions().get(i);
            assertEquals(actionOption.getId(), precheckOption.getId());
            assertEquals(actionOption.getName(), precheckOption.getName());
            assertEquals(actionOption.getType(), precheckOption.getType());
        }

        // 预检不推进流程：记录仍保持待办
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(boss.getUserId()).size());
    }

    /**
     * 场景：多身份参与人——预检按请求声明的身份校验办理权限，候选范围保留参与人身份。
     */
    @Test
    void should_respect_operator_identity() {
        // given
        User creator = User.withIdentity(1, "creator", "department1");
        User boss = User.withIdentity(2, "boss", "department2");
        User candidate = User.withIdentity(3, "candidate", "department3");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定",
                "def run(request){return [" + "new com.codingapi.flow.operator.OperatorKey(3, 'department3')" + "]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);
        assertEquals("department2", bRecord.getCurrentOperatorIdentity());

        FlowActionPrecheckItem correctIdentity = precheckItem(bRecord, data, passAction(bNode), boss);
        correctIdentity.getAdvice().setOperatorIdentity("department2");

        // when
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(correctIdentity));

        // then
        assertEquals(1, results.size());
        NodeOption option = results.get(0).getOptions().get(0);
        assertEquals(cNode.getId(), option.getId());
        assertEquals(1, option.getOperators().size());
        assertEquals(3L, option.getOperators().get(0).getUserId());
        assertEquals("department3", option.getOperators().get(0).getIdentity());

        // 以其他身份办理同一待办应被拒绝（与 action 权限口径一致）
        FlowActionPrecheckItem wrongIdentity = precheckItem(bRecord, data, passAction(bNode), boss);
        wrongIdentity.getAdvice().setOperatorIdentity("department1");
        assertThrows(FlowStateException.class,
                () -> factory.flowService.precheck(precheckRequest(wrongIdentity)));
    }

    /**
     * 场景：预检严格只读——不落库、不推进流程、不产生事件、不写入审批人分配。
     */
    @Test
    void should_not_mutate_state_or_publish_events_during_precheck() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);
        String processId = bRecord.getProcessId();
        int recordCountBefore = factory.flowRecordRepository.findProcessRecords(processId).size();
        int todoCountBefore = factory.flowTodoRecordRepository.findAll().size();
        int mergeCountBefore = factory.flowTodoMergeRepository.findAll().size();
        int assignmentCountBefore = factory.flowOperatorAssignmentRepository
                .findOperators(processId, cNode.getId()).size();

        List<IFlowEvent> events = new ArrayList<>();
        IFlowEventPublisher publisher = events::add;
        FlowEventPublisher.register(publisher);

        try {
            // when
            List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                    precheckItem(bRecord, data, passAction(bNode), boss)));

            // then
            assertEquals(1, results.get(0).getOptions().size());
            assertTrue(events.isEmpty(), "预检不得产生任何流程事件");
        } finally {
            FlowEventPublisher.unregister(publisher);
        }

        FlowRecord after = factory.flowRecordRepository.get(bRecord.getId());
        assertNotNull(after);
        assertTrue(after.isTodo(), "预检不得推进或办结记录");
        assertEquals(bRecord.getNodeId(), after.getNodeId());
        assertEquals(bRecord.getActionId(), after.getActionId());
        assertEquals(recordCountBefore, factory.flowRecordRepository.findProcessRecords(processId).size());
        assertEquals(todoCountBefore, factory.flowTodoRecordRepository.findAll().size());
        assertEquals(mergeCountBefore, factory.flowTodoMergeRepository.findAll().size());
        assertEquals(assignmentCountBefore,
                factory.flowOperatorAssignmentRepository.findOperators(processId, cNode.getId()).size());
        assertTrue(factory.flowRecordRepository.findTodoByOperator(candidate.getUserId()).isEmpty());
    }

    /**
     * 场景：预检请求校验语义与 action 一致（records 非空、recordId/formData/advice 必填、意见长度上限）。
     */
    @Test
    void should_reject_invalid_precheck_requests_like_action() {
        // given
        FlowActionPrecheckRequest emptyRequest = new FlowActionPrecheckRequest();
        emptyRequest.setRecords(List.of());
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(emptyRequest));

        FlowActionPrecheckRequest emptyRecords = new FlowActionPrecheckRequest();
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(emptyRecords));

        FlowActionPrecheckItem missingRecordId = new FlowActionPrecheckItem();
        missingRecordId.setFormData(Map.of("name", "lorne"));
        missingRecordId.setAdvice(new FlowActionPrecheckAdviceBody("action", "同意", 1));
        FlowActionPrecheckRequest request = new FlowActionPrecheckRequest();
        request.setRecords(List.of(missingRecordId));
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(request));

        FlowActionPrecheckItem missingFormData = new FlowActionPrecheckItem();
        missingFormData.setRecordId(1);
        missingFormData.setAdvice(new FlowActionPrecheckAdviceBody("action", "同意", 1));
        request.setRecords(List.of(missingFormData));
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(request));

        FlowActionPrecheckItem missingAdvice = new FlowActionPrecheckItem();
        missingAdvice.setRecordId(1);
        missingAdvice.setFormData(Map.of("name", "lorne"));
        request.setRecords(List.of(missingAdvice));
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(request));

        FlowActionPrecheckItem blankAction = precheckItem(1L, Map.of("name", "lorne"), "", 1);
        request.setRecords(List.of(blankAction));
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(request));

        FlowActionPrecheckItem tooLongAdvice = precheckItem(1L, Map.of("name", "lorne"), "action", 1);
        tooLongAdvice.getAdvice().setAdvice("a".repeat(FlowAdviceBody.ADVICE_MAX_LENGTH + 1));
        request.setRecords(List.of(tooLongAdvice));
        assertThrows(FlowValidationException.class, () -> factory.flowService.precheck(request));

        // 记录不存在
        FlowActionPrecheckItem missingRecord = precheckItem(9999L, Map.of("name", "lorne"), "action", 1);
        request.setRecords(List.of(missingRecord));
        assertThrows(FlowNotFoundException.class, () -> factory.flowService.precheck(request));
    }

    /**
     * 场景：已办结记录预检应返回与 action 一致的「记录已办结」状态异常。
     */
    @Test
    void should_reject_done_record_like_action() {
        // given
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);
        assertNull(submit(workflow, bNode, bRecord, boss, data, null,
                Map.of(cNode.getId(), List.of(candidate.getUserId()))));
        assertTrue(!factory.flowRecordRepository.get(bRecord.getId()).isTodo());

        // when / then
        FlowActionPrecheckRequest request = precheckRequest(
                precheckItem(bRecord, data, passAction(bNode), boss));
        assertThrows(FlowStateException.class, () -> factory.flowService.precheck(request));
    }

    // ---------- 辅助方法 ----------

    private void save(User... users) {
        for (User user : users) {
            factory.userGateway.save(user);
        }
        GatewayContext.getInstance().setFlowOperatorGateway(factory.userGateway);
    }

    private Map<String, Object> data(int days) {
        return Map.of("name", "lorne", "days", days, "reason", "leave");
    }

    private FormFieldPermissionStrategy writePermission() {
        return new FormFieldPermissionStrategy(FormFieldPermissionsBuilder.builder()
                .addPermission("leave", "name", PermissionType.WRITE)
                .addPermission("leave", "days", PermissionType.WRITE)
                .addPermission("leave", "reason", PermissionType.WRITE)
                .build());
    }

    private Workflow workflow(User creator, IFlowNode... middleNodes) {
        FlowForm form = FlowFormBuilder.builder()
                .name("请假流程")
                .code("leave")
                .addField("请假人", "name", DataType.STRING)
                .addField("请假天数", "days", DataType.INTEGER)
                .addField("请假事由", "reason", DataType.STRING)
                .build();

        StartNode startNode = StartNode.builder()
                .strategies(NodeStrategyBuilder.builder().addStrategy(writePermission()).build())
                .build();

        WorkflowBuilder builder = WorkflowBuilder.builder()
                .title("请假流程")
                .code("leave")
                .createdOperator(creator)
                .form(form)
                .addNode(startNode);
        for (IFlowNode node : middleNodes) {
            builder.addNode(node);
        }
        return builder.addNode(EndNode.builder().build()).build();
    }

    private ApprovalNode approvalNode(String name, String operatorScript, boolean mergeable) {
        NodeStrategyBuilder strategyBuilder = NodeStrategyBuilder.builder()
                .addStrategy(writePermission())
                .addStrategy(new OperatorLoadStrategy(
                        FlowGroovyScriptFactory.createOperatorLoadScript(operatorScript).getKey()));
        if (mergeable) {
            strategyBuilder.addStrategy(new RecordMergeStrategy(true));
        }
        return ApprovalNode.builder()
                .name(name)
                .strategies(strategyBuilder.build())
                .build();
    }

    private ApprovalNode approverSelectNode(String name, String rangeScript, int maxOperatorCount) {
        return ApprovalNode.builder()
                .name(name)
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(writePermission())
                        .addStrategy(OperatorLoadStrategy.approverSelectStrategy(rangeScript, maxOperatorCount))
                        .build())
                .build();
    }

    private IFlowAction passAction(IFlowNode node) {
        return node.actionManager().getActions().get(0);
    }

    private FlowRecord createAtBoss(Workflow workflow, User creator, User boss, Map<String, Object> data) {
        Set<Long> beforeIds = new HashSet<>();
        for (FlowRecord record : factory.flowRecordRepository.findTodoByOperator(boss.getUserId())) {
            beforeIds.add(record.getId());
        }

        List<IFlowAction> startActions = workflow.getStartNode().actionManager().getActions();
        FlowCreateRequest createRequest = new FlowCreateRequest();
        createRequest.setWorkCode(workflow.getCode());
        createRequest.setFormData(data);
        createRequest.setActionId(startActions.get(0).id());
        createRequest.setOperatorId(creator.getUserId());
        factory.flowService.create(createRequest);

        FlowRecord startRecord = factory.flowRecordRepository.findTodoByOperator(creator.getUserId()).stream()
                .filter(record -> record.getNodeId().equals(workflow.getStartNode().getId()))
                .findFirst()
                .orElseThrow();

        FlowActionRequest actionRequest = new FlowActionRequest();
        actionRequest.setFormData(data);
        actionRequest.setRecordId(startRecord.getId());
        actionRequest.setAdvice(new FlowAdviceBody(startActions.get(0).id(), "提交", creator.getUserId()));
        factory.flowService.action(actionRequest);

        return factory.flowRecordRepository.findTodoByOperator(boss.getUserId()).stream()
                .filter(record -> !beforeIds.contains(record.getId()))
                .findFirst()
                .orElseThrow();
    }

    private ActionResponse submit(Workflow workflow,
                                  IFlowNode node,
                                  FlowRecord record,
                                  User operator,
                                  Map<String, Object> data,
                                  String manualNodeId,
                                  Map<String, List<Long>> operatorSelectMap) {
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(record.getId());
        FlowAdviceBody advice = new FlowAdviceBody(passAction(node).id(), "同意", operator.getUserId());
        advice.setManualNodeId(manualNodeId);
        advice.setOperatorSelectMap(operatorSelectMap);
        request.setAdvice(advice);
        return factory.flowService.action(request);
    }

    private FlowActionPrecheckRequest precheckRequest(FlowActionPrecheckItem... items) {
        FlowActionPrecheckRequest request = new FlowActionPrecheckRequest();
        request.setRecords(List.of(items));
        return request;
    }

    private FlowActionPrecheckItem precheckItem(FlowRecord record,
                                                Map<String, Object> data,
                                                IFlowAction action,
                                                User operator) {
        return precheckItem(record.getId(), data, action.id(), operator.getUserId());
    }

    private FlowActionPrecheckItem precheckItem(long recordId,
                                                Map<String, Object> data,
                                                String actionId,
                                                long operatorId) {
        FlowActionPrecheckItem item = new FlowActionPrecheckItem();
        item.setRecordId(recordId);
        item.setFormData(data);
        item.setAdvice(new FlowActionPrecheckAdviceBody(actionId, "同意", operatorId));
        return item;
    }

    private void assertOption(NodeOption option,
                              String id,
                              String name,
                              int maxOperatorCount,
                              Long... expectedOperatorIds) {
        assertEquals(id, option.getId());
        assertEquals(name, option.getName());
        assertEquals("APPROVAL", option.getType());
        assertEquals(maxOperatorCount, option.getMaxOperatorCount());
        assertEquals(List.of(expectedOperatorIds), operatorIds(option));
    }

    private List<Long> operatorIds(NodeOption option) {
        return option.getOperators().stream().map(operator -> operator.getUserId()).toList();
    }

    /**
     * 提取选人需求签名中后端可确定的全部字段，用于验证同签记录结果一致。
     */
    private String signature(List<NodeOption> options) {
        StringBuilder builder = new StringBuilder();
        for (NodeOption option : options) {
            builder.append(option.getId()).append('|')
                    .append(option.getName()).append('|')
                    .append(option.getType()).append('|')
                    .append(option.getMaxOperatorCount()).append('|')
                    .append(operatorIds(option)).append(';');
        }
        return builder.toString();
    }
}
