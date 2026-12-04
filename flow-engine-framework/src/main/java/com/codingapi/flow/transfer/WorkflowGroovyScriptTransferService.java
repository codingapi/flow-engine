package com.codingapi.flow.transfer;

import com.codingapi.flow.exception.WorkflowTransferException;
import com.codingapi.flow.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.ref.ScriptRefFields;
import com.codingapi.flow.script.ref.ScriptRefScanner;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 与 Schema 版本无关的脚本引用收集、重建与替换能力。
 * <p>
 * framework 只扫描自有 {@code @FlowScriptRef} 字段并回写引用；
 * 「引用 -> 正文」「正文 -> 引用」的转换全部交给脚本 Gateway 实现。
 */
public class WorkflowGroovyScriptTransferService {

    /** 收集目标对象引用的全部脚本正文。 */
    public Map<String, String> exportScripts(Collection<?> targets) {
        ScriptRefFields fields = ScriptRefScanner.scanAll(targets);
        if (fields.isEmpty()) {
            return new LinkedHashMap<>();
        }
        List<String> refs = fields.values();
        Map<String, String> exported = FlowScriptGatewayContext.getInstance().resolver().export(refs);
        Map<String, String> scripts = new LinkedHashMap<>();
        for (String ref : refs) {
            String content = exported == null ? null : exported.get(ref);
            if (content == null) {
                throw WorkflowTransferException.scriptNotFound(ref);
            }
            scripts.putIfAbsent(ref, content);
        }
        return scripts;
    }

    /**
     * 兼容历史设计数据：把字段中的内联正文交给实现归一化为引用。
     * 实现若采用正文模式，可原样返回，framework 不再强制转换为 key。
     */
    public void normalizeInlineScripts(Object target) {
        if (target == null) {
            return;
        }
        ScriptRefFields fields = ScriptRefScanner.scan(target);
        Map<String, String> types = fields.types();
        fields.update(ref -> FlowScriptGatewayContext.getInstance()
                .editor().normalize(ref, types.get(ref)));
    }

    /** 按脚本引用所属类型重建，并把所有旧引用替换为新引用。 */
    public Map<String, String> rebuildScripts(Collection<?> targets, Map<String, String> scriptContents) {
        ScriptRefFields fields = ScriptRefScanner.scanAll(targets);
        List<String> refs = fields.values();
        Map<String, String> types = fields.types();

        Set<String> unreferencedScriptKeys = new LinkedHashSet<>(scriptContents.keySet());
        unreferencedScriptKeys.removeAll(refs);
        if (!unreferencedScriptKeys.isEmpty()) {
            throw WorkflowTransferException.invalidSchema(
                    String.format("groovyScripts contains unreferenced keys: %s", unreferencedScriptKeys));
        }

        Map<String, String> contents = new LinkedHashMap<>();
        for (String ref : refs) {
            String content = scriptContents.get(ref);
            if (content == null && looksLikeInlineScript(ref)) {
                content = ref;
            }
            contents.put(ref, content);
        }
        Map<String, String> mapping = FlowScriptGatewayContext.getInstance()
                .editor().onImport(contents, types);
        fields.update(ref -> mapping.getOrDefault(ref, ref));
        return mapping;
    }

    private boolean looksLikeInlineScript(String value) {
        return value != null && (value.contains("def run") || value.contains("\n") || value.contains("\r"));
    }
}
