package com.codingapi.flow.workflow;

import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.builder.ActionBuilder;
import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.ConditionBranchNode;
import com.codingapi.flow.node.nodes.ConditionNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 节点 id 唯一性校验（issue #336）。
 */
class WorkflowNodeIdValidationTest {

    /**
     * 测试目标：顶层节点 id 重复必须被校验阻断。
     */
    @Test
    void shouldRejectDuplicatedTopLevelNodeId() {
        Workflow workflow = WorkflowBuilder.builder()
                .id("workflow-dup")
                .code("workflow-dup")
                .title("重复id流程")
                .form(form())
                .addNode(StartNode.builder().id("duplicated").name("开始").build())
                .addNode(ApprovalNode.builder().id("duplicated").name("审批").build())
                .addNode(EndNode.builder().id("end").name("结束").build())
                .build(false);

        FlowValidationException exception = assertThrows(FlowValidationException.class,
                workflow::verifyNodeIds);
        assertTrue(exception.getMessage().contains("duplicated"));
    }

    /**
     * 测试目标：嵌套在 blocks 内的节点 id 与顶层重复也必须被校验。
     */
    @Test
    void shouldRejectDuplicatedNodeIdAcrossBlocks() {
        ConditionBranchNode branch = ConditionBranchNode.builder()
                .id("duplicated")
                .name("分支")
                .blocks(ApprovalNode.builder().id("nested-approval").name("分支审批").build())
                .build();
        ConditionNode condition = ConditionNode.builder()
                .id("condition")
                .name("条件")
                .blocks(branch)
                .build();

        Workflow workflow = WorkflowBuilder.builder()
                .id("workflow-nested-dup")
                .code("workflow-nested-dup")
                .title("嵌套重复id流程")
                .form(form())
                .addNode(StartNode.builder().id("duplicated").name("开始").build())
                .addNode(condition)
                .addNode(EndNode.builder().id("end").name("结束").build())
                .build(false);

        FlowValidationException exception = assertThrows(FlowValidationException.class,
                workflow::verifyNodeIds);
        assertTrue(exception.getMessage().contains("duplicated"));
    }

    /**
     * 测试目标：空节点 id 必须被校验阻断。
     */
    @Test
    void shouldRejectBlankNodeId() {
        Workflow workflow = WorkflowBuilder.builder()
                .id("workflow-blank-id")
                .code("workflow-blank-id")
                .title("空id流程")
                .form(form())
                .addNode(StartNode.builder().id("").name("开始").build())
                .addNode(EndNode.builder().id("end").name("结束").build())
                .build(false);

        assertThrows(FlowValidationException.class, workflow::verifyNodeIds);
    }

    /**
     * 测试目标：保存接口在写入前阻断重复 id。
     */
    @Test
    void shouldRejectSaveWithDuplicatedNodeId() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        ApprovalNode approval = ApprovalNode.builder()
                .id("duplicated")
                .name("审批")
                .actions(ActionBuilder.builder().addAction(PassAction.defaultAction()).build())
                .build();
        Workflow workflow = WorkflowBuilder.builder()
                .id("workflow-save-dup")
                .code("workflow-save-dup")
                .title("保存重复id流程")
                .form(form())
                .addNode(StartNode.builder().id("duplicated").name("开始").build())
                .addNode(approval)
                .addNode(EndNode.builder().id("end").name("结束").build())
                .build(false);

        assertThrows(FlowValidationException.class, () -> factory.workflowService.saveWorkflow(workflow));
    }

    /**
     * 测试目标：正常唯一 id 不回归。
     */
    @Test
    void shouldAcceptUniqueNodeIds() {
        Workflow workflow = WorkflowBuilder.builder()
                .id("workflow-unique")
                .code("workflow-unique")
                .title("唯一id流程")
                .form(form())
                .addNode(StartNode.builder().id("start").name("开始").build())
                .addNode(ApprovalNode.builder().id("approval").name("审批").build())
                .addNode(EndNode.builder().id("end").name("结束").build())
                .build(false);

        assertDoesNotThrow(workflow::verifyNodeIds);
    }

    private FlowForm form() {
        return FlowFormBuilder.builder()
                .name("测试表单")
                .code("test-form")
                .addField("说明", "description", DataType.STRING)
                .build();
    }
}