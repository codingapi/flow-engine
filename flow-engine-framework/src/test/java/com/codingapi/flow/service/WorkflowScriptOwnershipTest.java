package com.codingapi.flow.service;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.action.actions.PassAction;
import com.codingapi.flow.action.actions.RejectAction;
import com.codingapi.flow.builder.ActionBuilder;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.node.BaseFlowNode;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.repository.WorkflowRepository;
import com.codingapi.flow.repository.WorkflowRepositoryImpl;
import com.codingapi.flow.script.TestScriptSupport;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.ref.FlowScriptRefs;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import com.codingapi.flow.workflow.WorkflowVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本归属契约（issue #331）：
 * <ul>
 *     <li>一个流程一套脚本：导入 / 版本另存都必须创建新的脚本 ref，不与他人共享 key；</li>
 *     <li>运行时快照携带脚本正文，不依赖设计态脚本行；</li>
 *     <li>删除流程只清理本流程独占且不再被引用的脚本行；</li>
 *     <li>脚本行缺失（脏数据）时删除仍可完成，不进入自锁死；</li>
 *     <li>删除节点/动作后保存，孤儿脚本行被清理。</li>
 * </ul>
 */
class WorkflowScriptOwnershipTest {

    @BeforeEach
    void resetScripts() {
        TestScriptSupport.reset();
    }

    /**
     * 测试目标：两个流程共享同一脚本 key 时，删除一个流程不能删除共享脚本行。
     * 前置条件：流程 A 保存后，流程 B 直接引用 A 的脚本 key（模拟历史共享数据）。
     * 执行步骤：删除 A。
     * 期望断言：A 的独占脚本被清理，B 仍在引用的共享脚本保留，B 仍可加载。
     */
    @Test
    void shouldKeepSharedScriptsWhenDeletingWorkflow() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        Workflow target = createWorkflow(factory, "workflow-owner", "归属流程", false);
        factory.workflowService.saveWorkflow(target);

        Set<String> targetKeys = new HashSet<>(FlowScriptRefs.keys(target));
        assertFalse(targetKeys.isEmpty(), "流程保存后必须生成脚本 key");
        String sharedKey = targetKeys.iterator().next();
        String sharedContent = TestScriptSupport.repository().load(sharedKey).content();

        Workflow other = createWorkflow(factory, "workflow-other", "其他流程", true);
        RejectAction rejectAction = RejectAction.defaultAction();
        rejectAction.setScriptRef(FlowScriptRef.of(sharedKey, sharedContent));
        ApprovalNode approval = ApprovalNode.builder()
                .id("other-approval")
                .name("其他审批")
                .actions(ActionBuilder.builder()
                        .addAction(PassAction.defaultAction())
                        .addAction(rejectAction)
                        .build())
                .build();
        other.getNodes().add(1, approval);
        factory.workflowService.saveWorkflow(other);

        assertNotNull(TestScriptSupport.repository().load(sharedKey));

        factory.workflowService.delete(target.getId());

        assertAllRemoved(targetKeys, sharedKey);
        assertNotNull(TestScriptSupport.repository().load(sharedKey),
                "仍被其他流程引用的脚本行必须保留");
        assertNotNull(factory.workflowService.getWorkflowById(other.getId()),
                "删除其他流程不能影响本流程加载");
        assertNull(factory.workflowService.getWorkflowById(target.getId()));
    }

    /**
     * 测试目标：删除流程时，即使既有脚本行已被外部删除（解析失败），删除仍可完成。
     * 前置条件：流程仓储读取定义时抛出脚本缺失异常。
     * 执行步骤：调用删除。
     * 期望断言：删除不抛异常，流程/版本定义被清理。
     */
    @Test
    void shouldDeleteWorkflowWhenScriptRowMissing() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        AtomicBoolean workflowDeleted = new AtomicBoolean(false);
        WorkflowRepository failingRepository = new WorkflowRepositoryImpl() {
            @Override
            public Workflow getById(String id) {
                throw FlowStateException.scriptContentMissing("missing-key", "Workflow#operatorCreateScript");
            }

            @Override
            public void delete(String id) {
                workflowDeleted.set(true);
                super.delete(id);
            }
        };
        WorkflowService service = new WorkflowService(
                factory.workflowVersionRepository,
                failingRepository,
                factory.workflowRuntimeRepository);

        assertDoesNotThrow(() -> service.delete("broken-workflow"));

        assertTrue(workflowDeleted.get(), "脚本解析失败时仍必须删除流程定义");
        assertTrue(factory.workflowVersionRepository.findVersion("broken-workflow").isEmpty());
    }

    /**
     * 测试目标：删除节点动作后再次保存，该动作独占的孤儿脚本行被清理。
     * 前置条件：流程已保存并包含一个自定义动作。
     * 执行步骤：移除自定义动作后保存流程。
     * 期望断言：动作脚本行消失，流程其余脚本保留且仍可加载。
     */
    @Test
    void shouldRemoveOrphanScriptsWhenActionDeleted() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        CustomAction customAction = CustomAction.defaultAction();
        customAction.setId("custom-action-1");
        Workflow workflow = createWorkflow(factory, "workflow-orphan", "孤儿脚本流程", true,
                customAction);
        factory.workflowService.saveWorkflow(workflow);

        Set<String> customKeys = new HashSet<>(FlowScriptRefs.keys(customAction));
        assertFalse(customKeys.isEmpty(), "自定义动作保存后必须生成脚本 key");
        customKeys.forEach(key -> assertNotNull(TestScriptSupport.repository().load(key)));

        Workflow editable = Workflow.formJson(workflow.toJson());
        IFlowNode approval = editable.getFlowNode("approval-node");
        removeAction(approval, "custom-action-1");
        factory.workflowService.saveWorkflow(editable);

        customKeys.forEach(key -> assertNull(TestScriptSupport.repository().load(key),
                "删除动作后其脚本行必须被清理: " + key));
        assertNotNull(factory.workflowService.getWorkflowById(workflow.getId()));
    }

    /**
     * 测试目标：版本另存为时复制并重建脚本 ref，新旧版本 key 不共享。
     * 前置条件：流程已有 V1 版本。
     * 执行步骤：用 V1 的设计数据另存 V2。
     * 期望断言：两版本 key 交集为空，V1 脚本行保留。
     */
    @Test
    void shouldCopyScriptRefsForNewVersion() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        Workflow v1 = createWorkflow(factory, "workflow-version", "版本复制流程", false);
        factory.workflowService.saveWorkflow(v1);
        Set<String> v1Keys = new HashSet<>(FlowScriptRefs.keys(v1));
        assertFalse(v1Keys.isEmpty());

        Workflow v2 = Workflow.formJson(v1.toJson());
        WorkflowVersion version = new WorkflowVersion(v2);
        version.setVersionName("v2");
        factory.workflowService.saveWorkflowVersion(version, true, false);

        Set<String> v2Keys = new HashSet<>(FlowScriptRefs.keys(version));
        assertFalse(v2Keys.isEmpty());
        Set<String> intersection = new HashSet<>(v1Keys);
        intersection.retainAll(v2Keys);
        assertTrue(intersection.isEmpty(), "版本另存必须创建新的脚本 key，不能继承上一版本: " + intersection);
        v1Keys.forEach(key -> assertNotNull(TestScriptSupport.repository().load(key),
                "旧版本脚本行必须保留: " + key));
        assertEquals(2, factory.workflowVersionRepository.findVersion(v1.getId()).size());
    }

    /**
     * 测试目标：删除单个版本时，只清理该版本独占的脚本行，不能删除其他流程仍在引用的 key。
     * 前置条件：版本中的自定义动作引用另一个流程的脚本 key。
     * 执行步骤：删除该版本。
     * 期望断言：共享 key 保留，版本独占 key 被清理。
     */
    @Test
    void shouldKeepSharedScriptsWhenDeletingVersion() {
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        Workflow owner = createWorkflow(factory, "workflow-version-owner", "共享脚本流程", false);
        factory.workflowService.saveWorkflow(owner);

        Set<String> ownerKeys = new HashSet<>(FlowScriptRefs.keys(owner));
        assertFalse(ownerKeys.isEmpty());
        String sharedKey = ownerKeys.iterator().next();
        String sharedContent = TestScriptSupport.repository().load(sharedKey).content();

        CustomAction customAction = CustomAction.defaultAction();
        customAction.setId("version-custom-action");
        Workflow deleting = createWorkflow(factory, "workflow-version-deleting", "待删版本流程", true,
                customAction);
        FlowScriptRefs.save(deleting);
        customAction.setScriptRef(FlowScriptRef.of(sharedKey, sharedContent));

        WorkflowVersion version = new WorkflowVersion(deleting);
        version.disableVersion();
        version.setVersionName("v-delete");
        factory.workflowVersionRepository.save(version);

        Set<String> versionKeys = new HashSet<>(FlowScriptRefs.keys(version));
        assertTrue(versionKeys.contains(sharedKey), "版本必须引用共享脚本 key");

        factory.workflowService.deleteVersion(version.getId());

        assertNotNull(TestScriptSupport.repository().load(sharedKey),
                "其他流程仍在引用的脚本行不能随版本删除");
        versionKeys.stream()
                .filter(key -> !key.equals(sharedKey))
                .forEach(key -> assertNull(TestScriptSupport.repository().load(key),
                        "版本独占脚本行必须被清理: " + key));
    }

    private void assertAllRemoved(Set<String> keys, String retainedKey) {
        keys.stream()
                .filter(key -> !key.equals(retainedKey))
                .forEach(key -> assertNull(TestScriptSupport.repository().load(key),
                        "流程独占脚本行必须被清理: " + key));
    }

    private Workflow createWorkflow(MyFlowServiceFactory factory,
                                    String id,
                                    String title,
                                    boolean withCustomAction) {
        return createWorkflow(factory, id, title, withCustomAction, null);
    }

    private Workflow createWorkflow(MyFlowServiceFactory factory,
                                    String id,
                                    String title,
                                    boolean withCustomAction,
                                    CustomAction customAction) {
        FlowForm form = FlowFormBuilder.builder()
                .name(title + "表单")
                .code(id + "-form")
                .addField("说明", "description", DataType.STRING)
                .build();

        ApprovalNode approval = ApprovalNode.builder()
                .id("approval-node")
                .name("审批")
                .build();
        if (withCustomAction && customAction != null) {
            List<IFlowAction> actions = new java.util.ArrayList<>(approval.getActions());
            actions.add(customAction);
            approval.setActions(actions);
        }

        return WorkflowBuilder.builder()
                .id(id)
                .code(id)
                .title(title)
                .form(form)
                .addNode(StartNode.builder().id(id + "-start").name("开始").build())
                .addNode(approval)
                .addNode(EndNode.builder().id(id + "-end").name("结束").build())
                .build(false);
    }

    /**
     * 从节点上移除指定动作（{@code setActions} 是合并语义，不能用于删除）。
     */
    private void removeAction(IFlowNode node, String actionId) {
        if (node instanceof BaseFlowNode baseNode) {
            baseNode.getActions().removeIf(action -> actionId.equals(action.id()));
        }
    }
}