package com.codingapi.flow.service;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.event.FlowEventPublisher;
import com.codingapi.flow.event.IFlowEvent;
import com.codingapi.flow.event.IFlowEventPublisher;
import com.codingapi.flow.exception.FlowExecutionException;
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
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.ManualBranchNode;
import com.codingapi.flow.node.nodes.ManualNode;
import com.codingapi.flow.node.nodes.StartNode;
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
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.strategy.node.AdviceStrategy;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * issue #346：通过动作合并弹框（预检校验口径拆分、自定义 PASS 对齐、人工分支下游预检与一次提交）。
 */
class FlowIssue346PassPrecheckTest {

    private MyFlowServiceFactory factory;

    @BeforeEach
    void setUp() {
        factory = new MyFlowServiceFactory();
    }

    /**
     * 场景：意见必填 + 签名必填节点，预检不携带意见与签名也应成功并返回下游选人需求；
     * 使用相同数据正式提交仍然校验意见/签名必填。
     */
    @Test
    void should_skip_advice_and_sign_required_in_precheck_but_keep_them_in_submit() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNodeWithAdvice("B审批", "def run(request){return [2]}", true,
                new AdviceStrategy(true, true, false));
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        // 预检：意见与签名均为空
        FlowActionPrecheckItem item = precheckItem(bRecord, data, passAction(bNode), boss);
        item.getAdvice().setAdvice(null);
        item.getAdvice().setSignKey(null);
        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(item));

        // then：跳过意见/签名必填，仍返回下游选人需求
        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertFalse(result.isConfirmationUndetermined());
        assertFalse(result.isManualNodeSelectRequired());
        assertEquals(1, result.getOptions().size());
        assertOption(result.getOptions().get(0), cNode.getId(), cNode.getName(), 1, 3L);

        // 正式提交：意见为空 → 报意见必填
        FlowActionRequest noAdviceRequest = actionRequest(bNode, bRecord, boss, data, null, null, null);
        noAdviceRequest.getAdvice().setAdvice(null);
        assertThrows(FlowValidationException.class, () -> factory.flowService.action(noAdviceRequest));

        // 正式提交：意见已填但签名为空 → 报签名必填
        FlowActionRequest noSignRequest = actionRequest(bNode, bRecord, boss, data, null, null, null);
        noSignRequest.getAdvice().setAdvice("同意");
        noSignRequest.getAdvice().setSignKey(null);
        assertThrows(FlowValidationException.class, () -> factory.flowService.action(noSignRequest));

        // 正式提交：意见与签名齐全后正常推进
        FlowActionRequest completeRequest = actionRequest(bNode, bRecord, boss, data, null,
                Map.of(cNode.getId(), List.of(candidate.getUserId())), null);
        completeRequest.getAdvice().setAdvice("同意");
        completeRequest.getAdvice().setSignKey("sign-key");
        assertNull(factory.flowService.action(completeRequest));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(candidate.getUserId()).size());
    }

    /**
     * 场景：意见/签名必填且下游为人工节点时，预检同样跳过输入项必填并返回人工分支需求。
     */
    @Test
    void should_return_manual_branch_requirement_in_precheck_when_advice_and_sign_required() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1User = new User(3, "c1User");
        User c2User = new User(4, "c2User");
        save(creator, boss, c1User, c2User);

        ApprovalNode bNode = approvalNodeWithAdvice("B审批", "def run(request){return [2]}", true,
                new AdviceStrategy(true, true, false));
        ManualBranchNode c1Branch = ManualBranchNode.builder()
                .name("C1分支")
                .blocks(approverSelectNode("C1审批人设定", "def run(request){return [3]}", 1))
                .order(1)
                .build();
        ManualBranchNode c2Branch = ManualBranchNode.builder()
                .name("C2分支")
                .blocks(approverSelectNode("C2审批人设定", "def run(request){return [4]}", 1))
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

        FlowActionPrecheckItem item = precheckItem(bRecord, data, passAction(bNode), boss);
        item.getAdvice().setAdvice(null);
        item.getAdvice().setSignKey(null);

        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(item));

        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertTrue(result.isManualNodeSelectRequired());
        assertTrue(result.getOptions().isEmpty());
        assertEquals(2, result.getManualNodeOptions().size());
        assertFalse(result.isConfirmationUndetermined());

        // 正式提交空意见仍报错
        FlowActionRequest noAdviceRequest = actionRequest(bNode, bRecord, boss, data, null, null, null);
        noAdviceRequest.getAdvice().setAdvice(null);
        assertThrows(FlowValidationException.class, () -> factory.flowService.action(noAdviceRequest));
    }

    /**
     * 场景：无办理权限（非当前待办人）预检失败。
     */
    @Test
    void should_reject_precheck_for_insufficient_permission() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User other = new User(3, "other");
        save(creator, boss, other);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        Workflow workflow = workflow(creator, bNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        FlowActionPrecheckItem item = precheckItem(bRecord, data, passAction(bNode), other);
        assertThrows(FlowStateException.class,
                () -> factory.flowService.precheck(precheckRequest(item)));
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
    }

    /**
     * 场景：已办结记录预检失败。
     */
    @Test
    void should_reject_precheck_for_done_record() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        save(creator, boss);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        Workflow workflow = workflow(creator, bNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        assertNull(submit(workflow, bNode, bRecord, boss, data, null, null));
        assertFalse(factory.flowRecordRepository.get(bRecord.getId()).isTodo());

        FlowActionPrecheckItem item = precheckItem(bRecord, data, passAction(bNode), boss);
        assertThrows(FlowStateException.class, () -> factory.flowService.precheck(precheckRequest(item)));
    }

    /**
     * 场景：动作不存在或已禁用时预检失败。
     */
    @Test
    void should_reject_precheck_for_invalid_or_disabled_action() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        save(creator, boss);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        PassAction disabledPass = (PassAction) passAction(bNode);
        disabledPass.setEnable(false);
        Workflow workflow = workflow(creator, bNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        FlowActionPrecheckItem invalid = precheckItem(bRecord, data, "not-exist-action", boss.getUserId());
        assertThrows(FlowNotFoundException.class,
                () -> factory.flowService.precheck(precheckRequest(invalid)));

        // 禁用默认通过动作后预检应拒绝
        FlowActionPrecheckItem disabled = precheckItem(bRecord, data, disabledPass.id(), boss.getUserId());
        assertThrows(FlowNotFoundException.class,
                () -> factory.flowService.precheck(precheckRequest(disabled)));
    }

    /**
     * 场景：业务表单必填字段缺失时预检失败（保留业务表单校验）。
     */
    @Test
    void should_reject_precheck_when_required_form_field_missing() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        save(creator, boss);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        Workflow workflow = workflow(creator, bNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        Map<String, Object> missingDays = Map.of("name", "lorne", "reason", "leave");
        FlowActionPrecheckItem item = precheckItem(bRecord, missingDays, passAction(bNode), boss);
        assertThrows(FlowValidationException.class,
                () -> factory.flowService.precheck(precheckRequest(item)));
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
    }

    /**
     * 场景：自定义动作静态返回 PASS 且下游需要设定审批人时，预检结果与实际提交响应一致，
     * 且预检严格只读（无事件、不写分配、不推进）。
     */
    @Test
    void should_align_custom_pass_precheck_with_submit_when_requirement_exists() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        CustomAction customPass = CustomAction.defaultAction();
        customPass.setTitle("自定义通过");
        bNode.actionManager().getActions().add(customPass);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);
        String processId = bRecord.getProcessId();
        int assignmentCountBefore = factory.flowOperatorAssignmentRepository
                .findOperators(processId, cNode.getId()).size();

        List<IFlowEvent> events = new ArrayList<>();
        IFlowEventPublisher publisher = events::add;
        FlowEventPublisher.register(publisher);
        List<FlowActionPrecheckResult> results;
        try {
            results = factory.flowService.precheck(precheckRequest(
                    precheckItem(bRecord, data, customPass.id(), boss.getUserId())));
        } finally {
            FlowEventPublisher.unregister(publisher);
        }

        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertFalse(result.isConfirmationUndetermined());
        assertFalse(result.isManualNodeSelectRequired());
        assertEquals(1, result.getOptions().size());
        assertOption(result.getOptions().get(0), cNode.getId(), cNode.getName(), 1, 3L);

        // 预检只读
        assertTrue(events.isEmpty());
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
        assertEquals(assignmentCountBefore,
                factory.flowOperatorAssignmentRepository.findOperators(processId, cNode.getId()).size());

        // 实际提交：自定义 PASS 委派给通过动作，返回相同的 OPERATOR_SELECT 选项
        ActionResponse response = submitAction(workflow, bNode, customPass, bRecord, boss, data, null, null);
        assertNotNull(response);
        assertEquals(ActionResponse.ResponseType.OPERATOR_SELECT, response.getResponseType());
        assertEquals(1, response.getOptions().size());
        NodeOption actionOption = response.getOptions().get(0);
        NodeOption precheckOption = result.getOptions().get(0);
        assertEquals(actionOption.getId(), precheckOption.getId());
        assertEquals(actionOption.getName(), precheckOption.getName());
        assertEquals(actionOption.getMaxOperatorCount(), precheckOption.getMaxOperatorCount());
        assertEquals(operatorIds(actionOption), operatorIds(precheckOption));

        // 选择审批人后提交成功推进
        assertNull(submitAction(workflow, bNode, customPass, bRecord, boss, data, null,
                Map.of(cNode.getId(), List.of(candidate.getUserId()))));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(candidate.getUserId()).size());
    }

    /**
     * 场景：自定义动作静态返回 PASS 且下游无需选人时，预检返回空需求（非无法判定），
     * 与实际提交直接推进一致。
     */
    @Test
    void should_align_custom_pass_precheck_with_submit_when_no_requirement() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        CustomAction customPass = CustomAction.defaultAction();
        customPass.setTitle("自定义通过");
        bNode.actionManager().getActions().add(customPass);
        ApprovalNode cNode = approvalNode("C审批", "def run(request){return [3]}", false);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, customPass.id(), boss.getUserId())));

        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertFalse(result.isConfirmationUndetermined());
        assertFalse(result.isManualNodeSelectRequired());
        assertTrue(result.getOptions().isEmpty());

        // 实际提交也无需选人，直接推进到 C
        assertNull(submitAction(workflow, bNode, customPass, bRecord, boss, data, null, null));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(candidate.getUserId()).size());
    }

    /**
     * 场景：自定义动作脚本动态决定动作类型（静态无法判定）时，预检返回明确的无法判定信号，
     * 不得当作空需求静默返回。
     */
    @Test
    void should_mark_precheck_undetermined_when_custom_trigger_type_is_dynamic() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        CustomAction customAction = CustomAction.defaultAction();
        customAction.setTitle("动态自定义");
        customAction.setScriptRef(FlowScriptRef.of(
                "def run(request){ if (request.getFormData().get('days') > 3) { return 'PASS' } else { return 'SAVE' } }"));
        bNode.actionManager().getActions().add(customAction);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(5);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, customAction.id(), boss.getUserId())));

        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertTrue(result.isConfirmationUndetermined());
        assertFalse(result.isManualNodeSelectRequired());
        assertTrue(result.getManualNodeOptions().isEmpty());
        assertTrue(result.getOptions().isEmpty());
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
    }

    /**
     * 场景：自定义动作静态指向非 PASS 动作时，预检按其目标分辨率返回空需求，
     * 不执行脚本也不推进流程。
     */
    @Test
    void should_return_empty_precheck_for_custom_non_pass_target() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User candidate = new User(3, "candidate");
        save(creator, boss, candidate);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        CustomAction customSave = CustomAction.defaultAction();
        customSave.setTitle("自定义保存");
        customSave.setScriptRef(FlowScriptRef.of("def run(request){return 'SAVE'}"));
        bNode.actionManager().getActions().add(customSave);
        ApprovalNode cNode = approverSelectNode("C审批人设定", "def run(request){return [3]}", 1);
        Workflow workflow = workflow(creator, bNode, cNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        List<FlowActionPrecheckResult> results = factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, customSave.id(), boss.getUserId())));

        assertEquals(1, results.size());
        FlowActionPrecheckResult result = results.get(0);
        assertFalse(result.isConfirmationUndetermined());
        assertFalse(result.isManualNodeSelectRequired());
        assertTrue(result.getOptions().isEmpty());
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
    }

    /**
     * 场景：自定义动作静态指向当前节点不存在的动作类型时，预检与正式执行一致抛出未找到异常。
     */
    @Test
    void should_reject_precheck_when_custom_target_action_not_found() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        save(creator, boss);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        CustomAction customUnknown = CustomAction.defaultAction();
        customUnknown.setTitle("自定义未知");
        customUnknown.setScriptRef(FlowScriptRef.of("def run(request){return 'UNKNOWN_ACTION'}"));
        bNode.actionManager().getActions().add(customUnknown);
        Workflow workflow = workflow(creator, bNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);

        assertThrows(FlowExecutionException.class, () -> factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, customUnknown.id(), boss.getUserId()))));
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
    }

    /**
     * 场景：下游为人工分支时，预检按是否携带 manualNodeId 分别返回分支需求 / 分支下游选人需求，
     * 选择无下游审批人设定的分支返回空需求；携带 manualNodeId 与选人参数一次提交即可推进。
     */
    @Test
    void should_precheck_manual_branch_downstream_and_submit_once_with_branch_and_operators() {
        User creator = new User(1, "creator");
        User boss = new User(2, "boss");
        User c1User = new User(3, "c1User");
        User c2User = new User(4, "c2User");
        User eUser = new User(5, "eUser");
        save(creator, boss, c1User, c2User, eUser);

        ApprovalNode bNode = approvalNode("B审批", "def run(request){return [2]}", true);
        ApprovalNode c1Node = approverSelectNode("C1审批人设定", "def run(request){return [3]}", 1);
        ApprovalNode c2Node = approverSelectNode("C2审批人设定", "def run(request){return [4]}", 1);
        ApprovalNode eNode = approvalNode("E审批", "def run(request){return [5]}", false);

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
        ManualBranchNode plainBranch = ManualBranchNode.builder()
                .name("无需选人分支")
                .blocks(eNode)
                .order(3)
                .build();
        ManualNode manualNode = ManualNode.builder()
                .name("B人工节点")
                .blocks(c1Branch, c2Branch, plainBranch)
                .build();
        Workflow workflow = workflow(creator, bNode, manualNode);
        factory.workflowService.saveWorkflow(workflow);

        Map<String, Object> data = data(1);
        FlowRecord bRecord = createAtBoss(workflow, creator, boss, data);
        IFlowAction passAction = passAction(bNode);

        // 未选分支：返回人工分支需求
        FlowActionPrecheckResult notSelected = factory.flowService.precheck(precheckRequest(
                precheckItem(bRecord, data, passAction, boss))).get(0);
        assertTrue(notSelected.isManualNodeSelectRequired());
        assertTrue(notSelected.getOptions().isEmpty());
        assertEquals(3, notSelected.getManualNodeOptions().size());

        // 选中 C1 分支：返回 C1 选人需求
        FlowActionPrecheckResult c1Selected = precheckManual(bRecord, data, passAction, boss, c1Branch.getId());
        assertFalse(c1Selected.isManualNodeSelectRequired());
        assertEquals(1, c1Selected.getOptions().size());
        assertOption(c1Selected.getOptions().get(0), c1Node.getId(), c1Node.getName(), 1, 3L);

        // 选中 C2 分支：返回 C2 选人需求
        FlowActionPrecheckResult c2Selected = precheckManual(bRecord, data, passAction, boss, c2Branch.getId());
        assertEquals(1, c2Selected.getOptions().size());
        assertEquals(c2Node.getId(), c2Selected.getOptions().get(0).getId());

        // 选中无需选人的分支：返回空 options
        FlowActionPrecheckResult plainSelected = precheckManual(bRecord, data, passAction, boss, plainBranch.getId());
        assertFalse(plainSelected.isManualNodeSelectRequired());
        assertFalse(plainSelected.isConfirmationUndetermined());
        assertTrue(plainSelected.getOptions().isEmpty());

        // 预检后仍保持待办，未写入分配关系
        assertTrue(factory.flowRecordRepository.get(bRecord.getId()).isTodo());
        assertTrue(factory.flowOperatorAssignmentRepository.findOperators(bRecord.getProcessId(), c1Node.getId()).isEmpty());

        // 一次提交携带人工分支与选人参数即可推进到 C1
        assertNull(submit(workflow, bNode, bRecord, boss, data, c1Branch.getId(),
                Map.of(c1Node.getId(), List.of(c1User.getUserId()))));
        assertEquals(1, factory.flowRecordRepository.findTodoByOperator(c1User.getUserId()).size());
        assertTrue(factory.flowRecordRepository.findTodoByOperator(c2User.getUserId()).isEmpty());
        assertTrue(factory.flowRecordRepository.findTodoByOperator(eUser.getUserId()).isEmpty());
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
                .code("leave-346")
                .createdOperator(creator)
                .form(form)
                .addNode(startNode);
        for (IFlowNode node : middleNodes) {
            builder.addNode(node);
        }
        return builder.addNode(EndNode.builder().build()).build();
    }

    private ApprovalNode approvalNode(String name, String operatorScript, boolean mergeable) {
        return approvalNodeWithAdvice(name, operatorScript, mergeable, AdviceStrategy.defaultStrategy());
    }

    private ApprovalNode approvalNodeWithAdvice(String name,
                                                String operatorScript,
                                                boolean mergeable,
                                                AdviceStrategy adviceStrategy) {
        NodeStrategyBuilder strategyBuilder = NodeStrategyBuilder.builder()
                .addStrategy(writePermission())
                .addStrategy(new OperatorLoadStrategy(
                        FlowGroovyScriptFactory.createOperatorLoadScript(operatorScript).getKey()))
                .addStrategy(adviceStrategy);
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
                        .addStrategy(AdviceStrategy.defaultStrategy())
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

    private FlowActionRequest actionRequest(IFlowNode node,
                                            FlowRecord record,
                                            User operator,
                                            Map<String, Object> data,
                                            String manualNodeId,
                                            Map<String, List<Long>> operatorSelectMap,
                                            String actionId) {
        FlowActionRequest request = new FlowActionRequest();
        request.setFormData(data);
        request.setRecordId(record.getId());
        FlowAdviceBody advice = new FlowAdviceBody(
                actionId != null ? actionId : passAction(node).id(), "同意", operator.getUserId());
        advice.setManualNodeId(manualNodeId);
        advice.setOperatorSelectMap(operatorSelectMap);
        request.setAdvice(advice);
        return request;
    }

    private ActionResponse submit(Workflow workflow,
                                  IFlowNode node,
                                  FlowRecord record,
                                  User operator,
                                  Map<String, Object> data,
                                  String manualNodeId,
                                  Map<String, List<Long>> operatorSelectMap) {
        return submitAction(workflow, node, passAction(node), record, operator, data,
                manualNodeId, operatorSelectMap);
    }

    private ActionResponse submitAction(Workflow workflow,
                                        IFlowNode node,
                                        IFlowAction action,
                                        FlowRecord record,
                                        User operator,
                                        Map<String, Object> data,
                                        String manualNodeId,
                                        Map<String, List<Long>> operatorSelectMap) {
        FlowActionRequest request = actionRequest(node, record, operator, data,
                manualNodeId, operatorSelectMap, action.id());
        return factory.flowService.action(request);
    }

    private FlowActionPrecheckResult precheckManual(FlowRecord record,
                                                    Map<String, Object> data,
                                                    IFlowAction action,
                                                    User operator,
                                                    String manualNodeId) {
        FlowActionPrecheckItem item = precheckItem(record, data, action, operator);
        item.getAdvice().setManualNodeId(manualNodeId);
        return factory.flowService.precheck(precheckRequest(item)).get(0);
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

    private FlowActionPrecheckItem precheckItem(FlowRecord record,
                                                Map<String, Object> data,
                                                String actionId,
                                                long operatorId) {
        return precheckItem(record.getId(), data, actionId, operatorId);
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
}
