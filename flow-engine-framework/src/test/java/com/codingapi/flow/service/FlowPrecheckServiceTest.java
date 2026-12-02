package com.codingapi.flow.service;

import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.pojo.body.FlowAdviceBody;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.pojo.request.FlowPrecheckRequest;
import com.codingapi.flow.pojo.response.PrecheckNode;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.strategy.node.OperatorSelectType;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 流程预检测试（issue #296）
 * <p>
 * 覆盖三种取人方式的预检结果、只读约束，以及「异常提示」在提交时的阻断行为。
 */
class FlowPrecheckServiceTest {

    private MyFlowServiceFactory factory;
    private User creator;
    private User approver;

    @BeforeEach
    void setUp() {
        factory = new MyFlowServiceFactory();
        creator = new User(1, "发起人");
        approver = new User(2, "审批人");
        factory.userGateway.save(creator);
        factory.userGateway.save(approver);
    }

    private Map<String, Object> formData() {
        return Map.of("title", "预检测试");
    }

    private Workflow buildWorkflow(String code, OperatorLoadStrategy approvalStrategy) {
        FlowForm form = FlowFormBuilder.builder()
                .name("预检流程")
                .code(code)
                .addField("标题", "title", DataType.STRING)
                .build();

        StartNode startNode = StartNode.builder().build();
        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("审批节点")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(approvalStrategy)
                        .build())
                .build();
        EndNode endNode = EndNode.builder().build();

        Workflow workflow = WorkflowBuilder.builder()
                .title("预检流程")
                .code(code)
                .createdOperator(creator)
                .form(form)
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(endNode)
                .build();
        factory.workflowService.saveWorkflow(workflow);
        return workflow;
    }

    private FlowPrecheckRequest createSceneRequest(Workflow workflow) {
        FlowPrecheckRequest request = new FlowPrecheckRequest();
        request.setWorkCode(workflow.getCode());
        request.setActionId(workflow.getStartNode().actionManager().getActions().get(0).id());
        request.setFormData(formData());
        request.setOperatorId(creator.getUserId());
        return request;
    }

    private long createAtStartNode(Workflow workflow) {
        FlowCreateRequest createRequest = new FlowCreateRequest();
        createRequest.setWorkCode(workflow.getCode());
        createRequest.setFormData(formData());
        createRequest.setActionId(workflow.getStartNode().actionManager().getActions().get(0).id());
        createRequest.setOperatorId(creator.getUserId());
        return factory.flowService.create(createRequest);
    }

    /**
     * 脚本模式已解析出人员：resolved=true，operators 有值，无需用户选择
     */
    @Test
    void should_resolve_operators_when_script_matched() {
        Workflow workflow = buildWorkflow("precheck-script",
                new OperatorLoadStrategy("def run(request){return [2]}"));

        List<PrecheckNode> nodes = factory.flowService.precheck(createSceneRequest(workflow));

        assertEquals(1, nodes.size());
        PrecheckNode node = nodes.get(0);
        assertEquals(OperatorSelectType.SCRIPT.name(), node.getSelectType());
        assertTrue(node.isResolved());
        assertFalse(node.isSelectable());
        assertEquals(1, node.getOperators().size());
        assertEquals(approver.getUserId(), node.getOperators().get(0).getUserId());
    }

    /**
     * 脚本模式未匹配到人员：resolved=false，并透传默认的异常提示文案（预检本身不抛异常）
     */
    @Test
    void should_return_prompt_message_when_script_matched_nothing() {
        Workflow workflow = buildWorkflow("precheck-empty",
                new OperatorLoadStrategy("def run(request){return []}"));

        List<PrecheckNode> nodes = factory.flowService.precheck(createSceneRequest(workflow));

        assertEquals(1, nodes.size());
        PrecheckNode node = nodes.get(0);
        assertFalse(node.isResolved());
        assertFalse(node.isSelectable());
        assertTrue(node.getOperators().isEmpty());
        assertNotNull(node.getMessage());
        assertTrue(node.getMessage().contains("审批人"));
    }

    /**
     * 发起人设定：尚无分配数据，返回可选范围并标记需要用户选择
     */
    @Test
    void should_return_candidates_when_initiator_select() {
        Workflow workflow = buildWorkflow("precheck-initiator",
                OperatorLoadStrategy.initiatorSelectStrategy("def run(request){return [2]}", 1));

        List<PrecheckNode> nodes = factory.flowService.precheck(createSceneRequest(workflow));

        assertEquals(1, nodes.size());
        PrecheckNode node = nodes.get(0);
        assertEquals(OperatorSelectType.INITIATOR_SELECT.name(), node.getSelectType());
        assertFalse(node.isResolved());
        assertTrue(node.isSelectable());
        assertEquals(1, node.getMaxOperatorCount());
        assertEquals(1, node.getCandidates().size());
        assertEquals(approver.getUserId(), node.getCandidates().get(0).getUserId());
    }

    /**
     * 审批人设定：同样返回可选范围，语义与发起人设定一致
     */
    @Test
    void should_return_candidates_when_approver_select() {
        Workflow workflow = buildWorkflow("precheck-approver",
                OperatorLoadStrategy.approverSelectStrategy("def run(request){return [2]}", 1));

        List<PrecheckNode> nodes = factory.flowService.precheck(createSceneRequest(workflow));

        assertEquals(1, nodes.size());
        PrecheckNode node = nodes.get(0);
        assertEquals(OperatorSelectType.APPROVER_SELECT.name(), node.getSelectType());
        assertFalse(node.isResolved());
        assertTrue(node.isSelectable());
        assertEquals(1, node.getCandidates().size());
    }

    /**
     * 审批场景按 recordId 预检直接下一节点，且不产生任何记录/待办
     */
    @Test
    void should_precheck_next_node_by_record_and_keep_readonly() {
        Workflow workflow = buildWorkflow("precheck-record",
                new OperatorLoadStrategy("def run(request){return [2]}"));
        long recordId = createAtStartNode(workflow);

        int todoBefore = factory.flowRecordRepository.findTodoByOperator(creator.getUserId()).size();
        int todoRecordBefore = factory.flowTodoRecordRepository.findByOperatorId(creator.getUserId()).size();

        FlowPrecheckRequest request = new FlowPrecheckRequest();
        request.setRecordId(recordId);
        request.setActionId(workflow.getStartNode().actionManager().getActions().get(0).id());
        request.setFormData(formData());
        request.setOperatorId(creator.getUserId());

        List<PrecheckNode> nodes = factory.flowService.precheck(request);

        assertEquals(1, nodes.size());
        assertTrue(nodes.get(0).isResolved());
        // 只读：预检前后记录与待办数量不变
        assertEquals(todoBefore, factory.flowRecordRepository.findTodoByOperator(creator.getUserId()).size());
        assertEquals(todoRecordBefore, factory.flowTodoRecordRepository.findByOperatorId(creator.getUserId()).size());
    }

    /**
     * 默认异常处理为「异常提示」：提交时直接阻断并抛出带文案的业务异常，不再静默回退到开始节点
     */
    @Test
    void should_block_action_when_next_node_has_no_operator_and_prompt_configured() {
        Workflow workflow = buildWorkflow("precheck-block",
                new OperatorLoadStrategy("def run(request){return []}"));
        long recordId = createAtStartNode(workflow);

        FlowActionRequest actionRequest = new FlowActionRequest();
        actionRequest.setRecordId(recordId);
        actionRequest.setFormData(formData());
        actionRequest.setAdvice(new FlowAdviceBody(
                workflow.getStartNode().actionManager().getActions().get(0).id(), "同意", creator.getUserId()));

        FlowValidationException exception = assertThrows(FlowValidationException.class,
                () -> factory.flowService.action(actionRequest));

        assertNotNull(exception.getMessage());
        assertTrue(exception.getMessage().contains("审批人"));
        // 流程没有被推进到下一节点：不存在审批人的待办
        assertTrue(factory.flowRecordRepository.findTodoByOperator(approver.getUserId()).isEmpty());
    }
}
