package com.codingapi.flow.script;

import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.gateway.impl.UserGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import com.codingapi.flow.user.User;
import com.codingapi.script.domain.ScriptKeyRef;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScriptRuntimeContextTest {

    private final UserGateway gateway = new UserGateway();

    @Test
    void execute1() {
        ScriptKeyRef ref = ScriptKeyRef.of("def run(abc){return 1}");

        int value = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.SUB_PROCESS, ref, Map.of(), 1);

        assertEquals(1, value);
    }

    @Test
    void execute2() {
        GatewayContext.getInstance().setFlowOperatorGateway(gateway);

        User user = new User(1, "codingapi");
        gateway.save(user);
        ScriptKeyRef ref = ScriptKeyRef.of("def run(abc){return $bind.getOperatorById(1)}");

        GroovyScriptBind bind = new GroovyScriptBind(FlowScriptContext.getInstance());
        IFlowOperator target = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.SUB_PROCESS, ref, Map.of("$bind", bind), 1);

        assertEquals(user, target);
    }

    @Test
    void direct_executor_should_pass_args() {
        FlowScriptTypes.ensureRegistered();
        com.codingapi.script.executor.ScriptExecutor executor = new com.codingapi.script.executor.ScriptExecutor();
        String result = executor.invoke(FlowScriptTypes.ROUTER,
                "def run(request){ return 'NEW' }", java.util.Map.of(), "request");
        assertEquals("NEW", result);
    }

    @Test
    void flow_context_should_pass_args() {
        FlowScriptTypes.ensureRegistered();
        String result = FlowScriptRuntimeContext.getInstance().invoke(FlowScriptTypes.ROUTER,
                com.codingapi.script.domain.ScriptKeyRef.of("def run(request){ return 'NEW' }"),
                java.util.Map.of(), "request");
        assertEquals("NEW", result);
    }

    @Test
    void should_register_all_metadata_types() {
        FlowScriptTypes.ensureRegistered();

        assertEquals(12, FlowScriptTypes.metadata().size());
    }
}
