package com.codingapi.flow.infra.script;

import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.script.gateway.FlowScriptExecutorGateway;
import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.gateway.FlowScriptRepositoryGateway;
import com.codingapi.flow.script.ref.FlowScriptMetadata;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.autoconfigure.ScriptAutoConfiguration;
import com.codingapi.script.context.ScriptKeyGeneratorContext;
import com.codingapi.script.context.ScriptMetadataContext;
import com.codingapi.script.domain.ScriptMetadata;
import com.codingapi.script.executor.ScriptExecutor;
import com.codingapi.script.metadata.ScriptMetadataProvider;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 脚本 Gateway 自动配置：把执行/存储实现注册进 framework 的 Gateway 上下文。
 * <p>
 * 依赖脚本 starter 先完成 ScriptKeyRefRepository 注册；本配置随后注册 Gateway、
 * flow 元数据与 18 字符 key 生成器。
 */
@AutoConfiguration(after = ScriptAutoConfiguration.class)
public class FlowScriptInfraAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public FlowScriptRepositoryGateway flowScriptRepositoryGateway() {
        return new FlowScriptRepositoryGatewayImpl();
    }

    @Bean
    @ConditionalOnMissingBean
    public FlowScriptExecutorGateway flowScriptExecutorGateway(ScriptExecutor scriptExecutor) {
        return new FlowScriptExecutorGatewayImpl(scriptExecutor);
    }

    @Bean
    public InitializingBean flowScriptGatewayRegister(FlowScriptRepositoryGateway repositoryGateway,
                                                      FlowScriptExecutorGateway executorGateway) {
        return () -> FlowScriptGatewayContext.getInstance().register(executorGateway, repositoryGateway);
    }

    @Bean
    public InitializingBean flowScriptMetadataRegister() {
        return () -> {
            for (FlowScriptMetadata metadata : FlowScriptTypes.metadata()) {
                ScriptMetadataContext.getInstance().register(toScriptMetadata(metadata));
            }
        };
    }

    @Bean
    public ScriptMetadataProvider flowScriptMetadataProvider() {
        return () -> FlowScriptTypes.metadata().stream().map(this::toScriptMetadata).toList();
    }

    @Bean
    public InitializingBean flowScriptKeyGeneratorRegister() {
        return () -> ScriptKeyGeneratorContext.getInstance()
                .setScriptKeyGenerator(metaType -> FlowIDGeneratorGatewayContext.getInstance().generateFlowScriptKey());
    }

    private ScriptMetadata toScriptMetadata(FlowScriptMetadata metadata) {
        return ScriptMetadata.builder(metadata.getType())
                .description(metadata.getDescription())
                .method(metadata.getMethod())
                .returnType(metadata.getReturnType())
                .binds(metadata.getBinds())
                .requests(metadata.getRequests())
                .tag(metadata.getTag())
                .remark(metadata.getRemark())
                .build();
    }
}
