package com.codingapi.flow.infra.script;

import com.codingapi.flow.script.ref.FlowScriptMetadata;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.context.ScriptMetadataContext;
import com.codingapi.script.domain.ScriptMetadata;
import com.codingapi.script.executor.ScriptExecutor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlowScriptExecutorGatewayImplTest {

    @BeforeAll
    static void registerMetadata() {
        for (FlowScriptMetadata metadata : FlowScriptTypes.metadata()) {
            ScriptMetadataContext.getInstance().register(ScriptMetadata.builder(metadata.getType())
                    .method(metadata.getMethod())
                    .returnType(metadata.getReturnType())
                    .binds(metadata.getBinds())
                    .requests(metadata.getRequests())
                    .build());
        }
    }

    @Test
    void should_delegate_to_script_executor() {
        FlowScriptExecutorGatewayImpl gateway = new FlowScriptExecutorGatewayImpl(new ScriptExecutor());

        String value = gateway.invoke(FlowScriptTypes.ROUTER,
                "def run(request){ return 'delegated' }", Map.of(), "request");

        assertEquals("delegated", value);
    }
}
