package com.codingapi.flow.infra.groovy;

import com.codingapi.flow.gateway.IScriptEditor;
import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.flow.gateway.IScriptGatewayProvider;
import com.codingapi.flow.gateway.IScriptResolver;
import com.codingapi.springboot.script.GroovyScript;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 正文模式：流程定义直接保存脚本正文，framework 与实现都不生成脚本 key。
 * <p>
 * 定义本身已固化脚本，因此运行时快照为空；保存、版本隔离、删除与导入重建均为空操作。
 */
public class InlineScriptGatewayProvider implements IScriptGatewayProvider,
        IScriptExecutor, IScriptResolver, IScriptEditor {

    @Override
    public IScriptExecutor executor() {
        return this;
    }

    @Override
    public IScriptResolver resolver() {
        return this;
    }

    @Override
    public IScriptEditor editor() {
        return this;
    }

    private GroovyScript build(String content) {
        return GroovyScript.builder("inline-" + Integer.toHexString(content.hashCode()))
                .script(content)
                .method("run")
                .build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T execute(String ref, Map<String, Object> binds, Object... args) {
        return (T) build(ref).invoke(binds, args);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T executeContent(String ref, String content, Map<String, Object> binds, Object... args) {
        return (T) build(content).invoke(binds, args);
    }

    @Override
    public String getScript(String ref) {
        return ref;
    }

    @Override
    public String resolve(String ref) {
        return ref;
    }

    /** 流程定义已自固化正文，无需运行时快照。 */
    @Override
    public Map<String, String> snapshot(Collection<String> refs) {
        return Collections.emptyMap();
    }

    @Override
    public Map<String, String> export(Collection<String> refs) {
        Map<String, String> scripts = new LinkedHashMap<>();
        for (String ref : refs) {
            scripts.put(ref, ref);
        }
        return scripts;
    }

    @Override
    public void onSave(Collection<String> refs) {
    }

    @Override
    public String onVersionCopy(String ref) {
        return ref;
    }

    @Override
    public void onDelete(Collection<String> refs) {
    }

    @Override
    public String normalize(String ref, String scriptType) {
        return ref;
    }

    @Override
    public Map<String, String> onImport(Map<String, String> contents, Map<String, String> refTypes) {
        return Collections.emptyMap();
    }
}
