package com.codingapi.flow.script.ref;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.springboot.script.GroovyScript;
import com.codingapi.springboot.script.cache.GroovyScriptCacheContext;
import com.codingapi.springboot.script.repository.GroovyScriptRepositoryContext;

import java.util.Map;
import java.util.function.Function;

/**
 * 迁移期实现：正文仍落在旧脚本仓储（{@code t_groovy_script}）。
 * <p>
 * 这样做的目的只有一个 —— 让「业务对象持 {@code ScriptKeyRef}」这件事可以独立于仓储替换先跑起来：
 * 落库格式、key 生成规则、缓存失效都与迁移前完全一致，存量数据零改动；
 * 等新一代脚本框架的仓储接入完成后，只需替换本实现，调用方（批量持久化、导入导出）不改。
 */
public class LegacyScriptKeyGateway implements FlowScriptKeyGateway {

    /**
     * 槽位类型 → 脚本工厂。
     * <p>
     * 新增一种脚本槽位只需在这里加一行，批量持久化与导入导出都按 metaType 查表，不写分支判断。
     */
    private static final Map<String, Function<String, GroovyScript>> FACTORIES = Map.of(
            FlowScriptTypes.CONDITION, FlowGroovyScriptFactory::createConditionScript
    );

    @Override
    public String persist(String metaType, String content) {
        Function<String, GroovyScript> factory = FACTORIES.get(metaType);
        if (factory == null) {
            throw FlowStateException.scriptMetaTypeNotSupported(metaType);
        }
        GroovyScript groovyScript = factory.apply(content);
        groovyScript.save();
        return groovyScript.getKey();
    }

    @Override
    public String contentOf(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        GroovyScript groovyScript = GroovyScriptCacheContext.getInstance().getGroovyScript(key);
        return groovyScript == null ? null : groovyScript.getScript();
    }

    @Override
    public void delete(String key) {
        GroovyScriptRepositoryContext.getInstance().delete(key);
        GroovyScriptCacheContext.getInstance().remove(key);
    }
}
