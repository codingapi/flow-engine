package com.codingapi.flow.script.node;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.user.User;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 取人脚本返回值测试（issue #303）
 *
 * <p>覆盖三种返回形态在脚本层的实际执行结果：{@code List<Long>}（默认身份）、
 * {@code List<OperatorKey>}（带身份）、{@code List<IFlowOperator>}（直接采用）。
 */
class OperatorLoadScriptTest {

    private final MyFlowServiceFactory factory = new MyFlowServiceFactory();

    private User creator;
    private FlowSession flowSession;

    @BeforeEach
    void setUp() {
        // 网关按 (人员id, 身份) 返回不同实例：缓存里存默认身份用户，创建者是它的 department1 副本
        User base = new User(1, "lorne");
        factory.userGateway.save(base);
        factory.userGateway.save(new User(2, "张三"));
        creator = base.asIdentity("department1");

        FlowForm form = FlowFormBuilder.builder()
                .name("请假流程")
                .code("leave")
                .addField("请假人", "name", DataType.STRING)
                .build();

        StartNode startNode = StartNode.builder().build();
        ApprovalNode approvalNode = ApprovalNode.builder().name("经理审批").build();
        EndNode endNode = EndNode.builder().build();

        Workflow workflow = WorkflowBuilder.builder()
                .title("请假流程")
                .code("leave")
                .createdOperator(creator)
                .form(form)
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(endNode)
                .build();

        FormData data = new FormData(form);
        data.getDataBody().set("name", "张三");

        flowSession = FlowSession.startSession(factory.repositoryHolder, creator, workflow, startNode,
                startNode.getActions().get(0), data, 0);
    }

    /**
     * 存量写法：返回人员 id 列表，默认身份
     */
    @Test
    void should_keep_default_identity_when_script_returns_ids() {
        List<IFlowOperator> operators = execute("""
                def run(request){
                    return [request.getCreatedOperatorId()]
                }
                """);

        assertEquals(1, operators.size());
        assertEquals(1, operators.get(0).getUserId());
        assertEquals(OperatorIdentity.DEFAULT.value(), operators.get(0).getIdentity());
    }

    /**
     * 新默认写法：创建者以「发起时的身份」参与，身份不再丢失
     */
    @Test
    void should_apply_created_identity_when_script_returns_operator_key() {
        List<IFlowOperator> operators = execute("""
                def run(request){
                    return [request.getCreatedOperatorKey()]
                }
                """);

        assertEquals(1, operators.size());
        assertEquals(1, operators.get(0).getUserId());
        assertEquals("department1", operators.get(0).getIdentity());
    }

    /**
     * 文档 §3.4 写法：直接返回带身份的操作者对象，不再抛 NumberFormatException
     */
    @Test
    void should_use_operator_object_when_script_returns_bind_operator() {
        List<IFlowOperator> operators = execute("""
                def run(request){
                    return [$bind.getOperatorByIdentity(2, 'department1')]
                }
                """);

        assertEquals(1, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals("department1", operators.get(0).getIdentity());
    }

    /**
     * 显式二元组：$bind.getOperatorKey 只构造标识，由解析器按身份回查
     */
    @Test
    void should_apply_identity_when_script_returns_bind_key() {
        List<IFlowOperator> operators = execute("""
                def run(request){
                    return [$bind.getOperatorKey(2, 'department2')]
                }
                """);

        assertEquals(1, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals("department2", operators.get(0).getIdentity());
    }

    /**
     * 单值与带身份写法混用，顺序保持脚本返回顺序
     */
    @Test
    void should_keep_script_order_when_forms_mixed() {
        List<IFlowOperator> operators = execute("""
                def run(request){
                    return [$bind.getOperatorKey(2, 'department2'), request.getCreatedOperatorId()]
                }
                """);

        assertEquals(2, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals("department2", operators.get(0).getIdentity());
        assertEquals(1, operators.get(1).getUserId());
        assertEquals(OperatorIdentity.DEFAULT.value(), operators.get(1).getIdentity());
    }

    /**
     * 脚本不写 {@code []} 时按单元素处理，保持存量脚本可用
     */
    @Test
    void should_wrap_single_value_when_script_returns_id() {
        List<IFlowOperator> operators = execute("""
                def run(request){
                    return request.getCreatedOperatorId()
                }
                """);

        assertEquals(1, operators.size());
        assertEquals(1, operators.get(0).getUserId());
    }

    /**
     * 非法返回值给出带上下文的校验异常，而不是 NumberFormatException
     */
    @Test
    void should_throw_validation_exception_when_script_returns_unsupported_element() {
        FlowValidationException exception = assertThrows(FlowValidationException.class, () -> execute("""
                def run(request){
                    return ['abc']
                }
                """));

        assertTrue(exception.getMessage().contains("operatorLoad"), exception.getMessage());
        assertTrue(exception.getMessage().contains("abc"), exception.getMessage());
    }

    private List<IFlowOperator> execute(String script) {
        OperatorLoadScript operatorLoadScript = new OperatorLoadScript(
                FlowGroovyScriptFactory.createOperatorLoadScript(script).getKey());
        return operatorLoadScript.execute(flowSession);
    }
}
