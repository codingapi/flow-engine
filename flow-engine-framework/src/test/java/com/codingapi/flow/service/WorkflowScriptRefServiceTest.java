package com.codingapi.flow.service;

import com.codingapi.flow.script.TestScriptSupport;
import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.action.actions.RejectAction;
import com.codingapi.flow.builder.ActionBuilder;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FormField;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.ConditionBranchNode;
import com.codingapi.flow.node.nodes.ConditionNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.script.node.NodeTitleScript;
import com.codingapi.flow.script.ref.FlowScriptRefs;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.strategy.node.NodeTitleStrategy;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowVersion;
import com.codingapi.flow.workflow.WorkflowBuilder;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;
import com.codingapi.flow.script.ref.FlowScriptRef;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流程定义保存：脚本写 t_script_key、流程 JSON 只写 key；版本复制换 key；运行时用快照正文。
 */
class WorkflowScriptRefServiceTest {

    private static final String INLINE_SCRIPT = """
            def run(request){
                return 'TERMINATE'
            }
            """;

    @Test
    void should_persist_script_as_key_and_return_refs_to_designer() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        RejectAction rejectAction = rejectAction();
        Workflow workflow = workflow(rejectAction);

        factory.workflowService.saveWorkflow(workflow);

        FlowScriptRef ref = rejectAction.getScript().getScript();
        assertNotNull(ref.key(), "保存后脚本必须有 key");
        assertFalse(ref.key().contains("def run"), "流程定义里只能写 key");
        assertEquals(INLINE_SCRIPT, TestScriptSupport.repository().load(ref.key()).content());

        String persistenceJson = workflow.toJson();
        assertTrue(persistenceJson.contains("\"" + ref.key() + "\""), "持久化 JSON 应包含脚本 key");
        assertFalse(persistenceJson.contains("def run"), "持久化 JSON 不得包含脚本正文");

        String designJson = workflow.toDesignJson();
        assertTrue(designJson.contains("\"content\""), "设计器 JSON 应包含脚本正文");
        assertTrue(designJson.contains("\"key\""), "设计器 JSON 应包含脚本 key");
        assertTrue(designJson.contains("def run"));
    }

    @Test
    void should_update_existing_key_on_normal_save() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        Workflow workflow = workflow(rejectAction());
        RejectAction nodeRejectAction = rejectAction(workflow);

        factory.workflowService.saveWorkflow(workflow);
        String firstKey = nodeRejectAction.getScript().getScript().key();

        String updatedScript = INLINE_SCRIPT.replace("TERMINATE", "pass");
        nodeRejectAction.setScriptRef(nodeRejectAction.getScript().getScript().change(updatedScript));
        factory.workflowService.saveWorkflow(workflow);
        String secondKey = nodeRejectAction.getScript().getScript().key();

        assertEquals(firstKey, secondKey, "普通保存已有 key 的脚本必须走更新，不能换 key");
        assertEquals(updatedScript, TestScriptSupport.repository().load(firstKey).content());
    }

    @Test
    void should_rotate_keys_when_creating_new_version() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        Workflow workflow = workflow(rejectAction());
        RejectAction nodeRejectAction = rejectAction(workflow);

        factory.workflowService.saveWorkflow(workflow);
        String oldKey = nodeRejectAction.getScript().getScript().key();

        WorkflowVersion version = new WorkflowVersion(workflow);
        version.setVersionName("v2");
        factory.workflowService.saveWorkflowVersion(version, true, true);
        String newKey = nodeRejectAction.getScript().getScript().key();

        assertNotEquals(oldKey, newKey, "创建新版本时应换新 key，历史版本继续引用旧 key");
        assertEquals(INLINE_SCRIPT, TestScriptSupport.repository().load(oldKey).content(),
                "历史版本引用的旧 key 正文不能被删除");
        assertEquals(INLINE_SCRIPT, TestScriptSupport.repository().load(newKey).content());
    }

    private RejectAction rejectAction(Workflow workflow) {
        return workflow.getNodes().stream()
                .filter(ApprovalNode.class::isInstance)
                .map(ApprovalNode.class::cast)
                .flatMap(node -> node.getActions().stream())
                .filter(RejectAction.class::isInstance)
                .map(RejectAction.class::cast)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void should_use_runtime_snapshot_after_script_row_changed() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("审批节点")
                .actions(ActionBuilder.builder()
                        .addAction(PassAction.defaultAction())
                        .addAction(rejectAction())
                        .build())
                .build();
        Workflow workflow = workflow(approvalNode);
        factory.workflowService.saveWorkflow(workflow);

        NodeTitleScript titleScript = approvalNode.strategyManager()
                .getStrategy(NodeTitleStrategy.class)
                .getNodeTitleScript();
        String titleKey = titleScript.getScript().key();
        String snapshotTitle = titleScript.getScript().content();
        assertNotNull(titleKey);

        WorkflowRuntime runtime = new WorkflowRuntime(workflow);
        TestScriptSupport.repository().save(FlowScriptTypes.NODE_TITLE,
                FlowScriptRef.of(titleKey, "def run(request){ return '设计期新标题' }"));

        Workflow runtimeWorkflow = runtime.toWorkflow();
        ApprovalNode runtimeNode = (ApprovalNode) runtimeWorkflow.getFlowNode(approvalNode.getId());
        NodeTitleScript runtimeTitleScript = runtimeNode.strategyManager()
                .getStrategy(NodeTitleStrategy.class)
                .getNodeTitleScript();

        assertEquals(snapshotTitle, runtimeTitleScript.getScript().content(),
                "运行时必须使用创建快照时的正文，不能读取设计期最新值");
        assertEquals(snapshotTitle, runtime.getScripts().get(titleKey));
    }

    @Test
    void should_scan_scripts_nested_in_condition_branches() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();

        ApprovalNode nestedApproval = ApprovalNode.builder()
                .name("分支内审批")
                .build();
        ConditionBranchNode branch = ConditionBranchNode.builder()
                .name("条件分支")
                .conditionScript("def run(request){return true}")
                .blocks(nestedApproval)
                .build();
        ConditionNode conditionNode = ConditionNode.builder()
                .name("条件控制")
                .blocks(branch)
                .build();
        Workflow workflow = WorkflowBuilder.builder()
                .id("workflow-nested-script")
                .code("workflow-nested-script")
                .title("嵌套脚本扫描")
                .createdOperator(new User(1, "tester"))
                .form(form())
                .addNode(conditionNode)
                .addNode(EndNode.builder().build())
                .build(false);

        factory.workflowService.saveWorkflow(workflow);

        NodeTitleScript nestedTitle = nestedApproval.strategyManager()
                .getStrategy(NodeTitleStrategy.class)
                .getNodeTitleScript();
        assertNotNull(nestedTitle.getScript().key(), "分支内节点的默认脚本也必须被扫描并落库");
        assertTrue(FlowScriptRefs.count(workflow) >= 10,
                "流程图深度超过上游扫描器上限时，flow 侧扫描器必须仍能找到全部槽位");
    }

    private Workflow workflow(RejectAction rejectAction) {
        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("审批节点")
                .actions(ActionBuilder.builder()
                        .addAction(PassAction.defaultAction())
                        .addAction(rejectAction)
                        .build())
                .build();
        return workflow(approvalNode);
    }

    private Workflow workflow(ApprovalNode approvalNode) {
        return WorkflowBuilder.builder()
                .id("workflow-script-ref-" + System.nanoTime())
                .code("workflow-script-ref")
                .title("脚本REF测试")
                .createdOperator(new User(1, "tester"))
                .form(form())
                .addNode(approvalNode)
                .addNode(EndNode.builder().build())
                .build(false);
    }

    private RejectAction rejectAction() {
        RejectAction rejectAction = RejectAction.defaultAction();
        rejectAction.setScript(INLINE_SCRIPT);
        return rejectAction;
    }

    private FlowForm form() {
        FormField field = new FormField();
        field.setCode("reason");
        field.setName("原因");
        field.setType("input");
        field.setDataType(DataType.STRING);

        FlowForm form = new FlowForm();
        form.setCode("leave");
        form.setName("请假单");
        form.setFields(List.of(field));
        form.setSubForms(List.of());
        return form;
    }
}
