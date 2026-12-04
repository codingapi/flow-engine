package com.codingapi.flow.infra.groovy;

import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.flow.infra.groovy.jpa.GroovyScriptEntityRepository;
import com.codingapi.flow.infra.groovy.jpa.NodeViewJavaScriptEntityRepository;
import com.codingapi.flow.infra.groovy.jpa.TempGroovyScriptEntityRepository;
import com.codingapi.flow.infra.groovy.register.ScriptExecutorRegister;
import com.codingapi.flow.infra.groovy.repository.impl.GroovyScriptRepositoryImpl;
import com.codingapi.flow.infra.groovy.repository.impl.NodeViewJavaScriptRepositoryImpl;
import com.codingapi.flow.infra.groovy.repository.impl.TempGroovyScriptRepositoryImpl;
import com.codingapi.flow.repository.NodeViewJavaScriptRepository;
import com.codingapi.springboot.script.repository.GroovyScriptRepository;
import com.codingapi.springboot.script.repository.TempGroovyScriptRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 脚本执行与脚本持久化的自动装配（issue #316）。
 * <p>
 * 接入方引入 starter 即获得三类脚本存储与 {@link IScriptExecutor} 实现，
 * 不再需要复制示例工程中的实体、仓储与转换器。
 * 所有 Bean 均以 {@code @ConditionalOnMissingBean} 声明，接入方自定义实现优先。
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
    @ConditionalOnMissingBean(IScriptExecutor.class)
    public IScriptExecutor scriptExecutor() {
        return new GroovyScriptExecutor();
    }

    @Bean
    public ScriptExecutorRegister scriptExecutorRegister(IScriptExecutor scriptExecutor) {
        return new ScriptExecutorRegister(scriptExecutor);
    }
}
