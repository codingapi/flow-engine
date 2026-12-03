package com.codingapi.flow.script;

import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.error.ErrorThrow;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.flow.script.node.ErrorTriggerScript;
import com.codingapi.flow.script.registry.DefaultScriptRegistry;
import com.codingapi.flow.script.registry.IScriptRegistry;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 异常触发脚本测试（issue #296）
 * <p>
 * 覆盖四种返回值解析、默认脚本的「异常提示」语义，以及业务方通过脚本注册中心覆盖默认文案。
 */
class ErrorTriggerScriptTest {

    private final MyFlowServiceFactory factory = new MyFlowServiceFactory();

    private IScriptRegistry originRegistry;

    private FlowSession flowSession;
    private User user;

    @BeforeEach
    void setUp() {
        originRegistry = ScriptRegistryContext.getInstance().getRegistry();

        user = new User(1, "lorne");
        factory.userGateway.save(user);

        FlowForm form = FlowFormBuilder.builder()
                .name("请假流程")
                .code("leave")
                .addField("请假人", "name", DataType.STRING)
                .addField("请假天数", "days", DataType.INTEGER)
                .addField("请假事由", "reason", DataType.STRING)
                .build();

        StartNode startNode = StartNode.builder()
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(new FormFieldPermissionStrategy(
                                FormFieldPermissionsBuilder.builder()
                                        .addPermission("leave", "name", PermissionType.READ)
                                        .addPermission("leave", "days", PermissionType.READ)
                                        .addPermission("leave", "reason", PermissionType.READ)
                                        .build()
                        ))
                        .build())
                .build();

        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("经理审批")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(new FormFieldPermissionStrategy(
                                FormFieldPermissionsBuilder.builder()
                                        .addPermission("leave", "name", PermissionType.READ)
                                        .addPermission("leave", "days", PermissionType.READ)
                                        .addPermission("leave", "reason", PermissionType.READ)
                                        .build()
                        ))
                        .addStrategy(new OperatorLoadStrategy("def run(request){return [request.getCreatedOperatorId()]}"))
                        .build()
                )
                .build();

        EndNode endNode = EndNode.builder().build();
        Workflow workflow = WorkflowBuilder.builder()
                .title("请假流程")
                .code("leave")
                .createdOperator(user)
                .form(form)
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(endNode)
                .build();

        FormData data = new FormData(form);
        data.getDataBody().set("name", "张三").set("days", 10).set("reason", "事由");

        flowSession = FlowSession.startSession(factory.repositoryHolder, user, workflow, startNode,
                startNode.getActions().get(0), data, 0);
    }

    @AfterEach
    void tearDown() {
        if (originRegistry != null) {
            ScriptRegistryContext.getInstance().setRegistry(originRegistry);
        }
    }

    /**
     * 默认脚本返回异常提示，不再静默回退到开始节点
     */
    @Test
    void should_return_prompt_when_default_script_executed() {
        ErrorThrow errorThrow = ErrorTriggerScript.defaultScript().execute(flowSession);

        assertTrue(errorThrow.isPrompt());
        assertFalse(errorThrow.isNode());
        assertFalse(errorThrow.hasOperators());
        assertNotNull(errorThrow.getMessage());
        assertTrue(errorThrow.getMessage().contains("审批人"));
    }

    /**
     * 历史写法：返回节点 id 时仍按节点跳转解析
     */
    @Test
    void should_parse_node_when_script_returns_string() {
        String script = """
                def run(request){
                    return request.getStartNode().getId();
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(flowSession);

        assertTrue(errorThrow.isNode());
        assertEquals(flowSession.getWorkflow().getStartNode().getId(), errorThrow.getNode().getId());
    }

    /**
     * 历史写法：返回人员 id 列表时按默认审批人兜底
     */
    @Test
    void should_parse_operators_when_script_returns_list() {
        String script = """
                def run(request){
                    return [request.getCreatedOperatorId()];
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(flowSession);

        assertFalse(errorThrow.isNode());
        assertFalse(errorThrow.isPrompt());
        assertEquals(user, errorThrow.getOperators().get(0));
    }

    /**
     * 历史写法：返回单个人员 id 时按默认审批人兜底
     */
    @Test
    void should_parse_operator_when_script_returns_number() {
        String script = """
                def run(request){
                    return request.getCreatedOperatorId();
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(flowSession);

        assertFalse(errorThrow.isNode());
        assertFalse(errorThrow.isPrompt());
        assertEquals(user, errorThrow.getOperators().get(0));
    }

    /**
     * 新写法：Map 形式声明异常提示与文案
     */
    @Test
    void should_parse_prompt_when_script_returns_map() {
        String script = """
                def run(request){
                    return [type:'prompt', message:'下一节点没有可用审批人'];
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(flowSession);

        assertTrue(errorThrow.isPrompt());
        assertEquals("下一节点没有可用审批人", errorThrow.getMessage());
    }

    /**
     * 业务方可以整体替换默认提示文案，而不只是改配置项
     */
    @Test
    void should_use_custom_default_message_when_registry_overridden() {
        ScriptRegistryContext.getInstance().setRegistry(new DefaultScriptRegistry() {
            @Override
            public String getErrorTriggerScript() {
                String script = """
                        def run(request){
                            return [type:'prompt', message:'业务方自定义提示：请联系流程管理员'];
                        }
                        """;
                return FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey();
            }
        });

        ErrorThrow errorThrow = ErrorTriggerScript.defaultScript().execute(flowSession);

        assertTrue(errorThrow.isPrompt());
        assertEquals("业务方自定义提示：请联系流程管理员", errorThrow.getMessage());
    }

    /**
     * 新写法：operators 返回 OperatorKey 列表，身份随记录落库（issue #303）
     */
    @Test
    void should_apply_identity_when_operators_returned_as_operator_keys() {
        FlowSession identitySession = sessionWithIdentity("department1");
        String script = """
                def run(request){
                    return [request.getCreatedOperatorKey()];
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(identitySession);

        assertFalse(errorThrow.isNode());
        assertFalse(errorThrow.isPrompt());
        assertEquals(1, errorThrow.getOperators().size());
        assertEquals(1, errorThrow.getOperators().get(0).getUserId());
        assertEquals("department1", errorThrow.getOperators().get(0).getIdentity());
    }

    /**
     * 新写法：operators 直接返回带身份的操作者对象（issue #303）
     */
    @Test
    void should_apply_identity_when_operators_returned_as_operator_objects() {
        FlowSession identitySession = sessionWithIdentity("department1");
        String script = """
                def run(request){
                    return [$bind.getOperatorByIdentity(1, 'department2')];
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(identitySession);

        assertEquals(1, errorThrow.getOperators().size());
        assertEquals("department2", errorThrow.getOperators().get(0).getIdentity());
    }

    /**
     * 新写法：operators 返回单个 OperatorKey（非列表），按单元素处理（issue #303）
     */
    @Test
    void should_apply_identity_when_single_operator_key_returned() {
        FlowSession identitySession = sessionWithIdentity("department1");
        String script = """
                def run(request){
                    return $bind.getOperatorKey(1, 'department2');
                }
                """;
        ErrorTriggerScript errorTriggerScript = new ErrorTriggerScript(
                FlowGroovyScriptFactory.createErrorTriggerScript(script).getKey());

        ErrorThrow errorThrow = errorTriggerScript.execute(identitySession);

        assertEquals(1, errorThrow.getOperators().size());
        assertEquals("department2", errorThrow.getOperators().get(0).getIdentity());
    }

    private FlowSession sessionWithIdentity(String identity) {
        return FlowSession.startSession(factory.repositoryHolder, user.asIdentity(identity),
                flowSession.getWorkflow(), flowSession.getCurrentNode(), flowSession.getCurrentAction(),
                flowSession.getFormData(), 0);
    }
}
