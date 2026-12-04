package com.codingapi.flow.infra.groovy;

import com.codingapi.flow.gateway.IScriptGatewayProvider;
import com.codingapi.flow.infra.groovy.jpa.GroovyScriptEntityRepository;
import com.codingapi.flow.infra.groovy.jpa.NodeViewJavaScriptEntityRepository;
import com.codingapi.flow.infra.groovy.jpa.TempGroovyScriptEntityRepository;
import com.codingapi.flow.infra.groovy.register.ScriptGatewayRegister;
import com.codingapi.flow.infra.groovy.repository.impl.GroovyScriptRepositoryImpl;
import com.codingapi.flow.infra.groovy.repository.impl.NodeViewJavaScriptRepositoryImpl;
import com.codingapi.flow.infra.groovy.repository.impl.TempGroovyScriptRepositoryImpl;
import com.codingapi.flow.repository.NodeViewJavaScriptRepository;
import com.codingapi.springboot.script.repository.GroovyScriptRepository;
import com.codingapi.springboot.script.repository.TempGroovyScriptRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 脚本能力自动装配（issue #316）。
 * <p>
 * 默认 key 模式：引用为脚本 key，正文由脚本仓储提供。设置
 * {@code flow.script.ref-mode=inline} 切换为正文模式：引用即脚本正文，不落脚本库。
 * 接入方提供自定义 {@link IScriptGatewayProvider} 时优先使用自定义实现。
 */
@Configuration
@ConditionalOnClass(name = "com.codingapi.springboot.script.GroovyScript")
public class AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GroovyScriptRepository.class)
    public GroovyScriptRepository groovyScriptRepository(GroovyScriptEntityRepository repository) {
        return new GroovyScriptRepositoryImpl(repository);
    }

    @Bean
    @ConditionalOnMissingBean(TempGroovyScriptRepository.class)
    public TempGroovyScriptRepository tempGroovyScriptRepository(TempGroovyScriptEntityRepository repository) {
        return new TempGroovyScriptRepositoryImpl(repository);
    }

    @Bean
    @ConditionalOnMissingBean(NodeViewJavaScriptRepository.class)
    public NodeViewJavaScriptRepository nodeViewJavaScriptRepository(NodeViewJavaScriptEntityRepository repository) {
        return new NodeViewJavaScriptRepositoryImpl(repository);
    }

    @Bean
    @ConditionalOnMissingBean(IScriptGatewayProvider.class)
    @ConditionalOnProperty(name = "flow.script.ref-mode", havingValue = "key", matchIfMissing = true)
    public IScriptGatewayProvider keyModeScriptGatewayProvider() {
        return new KeyModeScriptGatewayProvider();
    }

    @Bean
    @ConditionalOnMissingBean(IScriptGatewayProvider.class)
    @ConditionalOnProperty(name = "flow.script.ref-mode", havingValue = "inline")
    public IScriptGatewayProvider inlineScriptGatewayProvider() {
        return new InlineScriptGatewayProvider();
    }

    @Bean
    public ScriptGatewayRegister scriptGatewayRegister(IScriptGatewayProvider provider) {
        return new ScriptGatewayRegister(provider);
    }
}
