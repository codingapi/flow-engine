package com.codingapi.flow.infra.script;

import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.context.ScriptKeyGeneratorContext;
import com.codingapi.script.context.ScriptMetadataContext;
import com.codingapi.script.executor.ScriptExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowScriptInfraAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FlowScriptInfraAutoConfiguration.class))
            .withBean(ScriptExecutor.class, ScriptExecutor::new);

    @Test
    void should_register_gateways_metadata_and_key_generator() {
        FlowScriptGatewayContext.getInstance().clear();
        runner.run(context -> {
            assertNotNull(context.getBean(FlowScriptRepositoryGatewayImpl.class));
            assertNotNull(context.getBean(FlowScriptExecutorGatewayImpl.class));
            assertTrue(FlowScriptGatewayContext.getInstance().isRegistered());
            assertNotNull(ScriptMetadataContext.getInstance().requireByType(FlowScriptTypes.CONDITION));
            assertNotNull(ScriptKeyGeneratorContext.getInstance().generate(FlowScriptTypes.CONDITION));
        });
    }
}
