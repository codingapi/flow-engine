package com.codingapi.flow.transfer;

import com.codingapi.flow.exception.WorkflowTransferException;
import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptRefScanner;
import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.ref.FlowScriptRef;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 与 Schema 版本无关的脚本收集、重建与引用替换能力。
 * <p>
 * 导入导出文件保持 V1 格式：节点/动作里是脚本 key，脚本正文放在顶层 {@code groovyScripts}。
 * 这样外部集成与历史文件不需要改；REF 只存在于业务对象与脚本表。
 */
public class WorkflowGroovyScriptTransferService {

    /**
     * 收集目标对象引用的全部脚本正文。
     *
     * @param targets 目标对象（Workflow / WorkflowVersion 等）
     * @return key → content
     */
    public Map<String, String> exportScripts(Collection<?> targets) {
        Map<String, String> scripts = new LinkedHashMap<>();
        for (Object target : targets) {
            if (target == null) {
                continue;
            }
            for (FlowScriptRefScanner.Slot slot : FlowScriptRefScanner.scan(target)) {
                FlowScriptRef ref = slot.ref();
                if (ref == null || ref.key() == null || ref.key().isBlank()) {
                    continue;
                }
                String content = contentOf(ref, slot.describe());
                String previous = scripts.putIfAbsent(ref.key(), content);
                if (previous != null && !previous.equals(content)) {
                    throw WorkflowTransferException.invalidSchema(
                            String.format("Script key %s has different contents in the exported versions", ref.key()));
                }
            }
        }
        return scripts;
    }

    /**
     * 按脚本引用重建脚本，并把所有旧 key 替换为新 key。
     * <p>
     * 同一个旧 key 在多个槽位复用时只分配一个新 key，保证复用关系不变；
     * 新脚本写入失败时回滚本次已创建的全部脚本文档。
     *
     * @param targets        目标对象（Workflow / WorkflowVersion 等）
     * @param scriptContents 导入文件里的 key → content
     * @return 旧 key → 新 key
     */
    public Map<String, String> rebuildScripts(Collection<?> targets, Map<String, String> scriptContents) {
        Map<String, String> contents = scriptContents == null ? Map.of() : scriptContents;
        Map<String, String> scriptTypes = new LinkedHashMap<>();
        List<FlowScriptRefScanner.Slot> slots = new ArrayList<>();
        for (Object target : targets) {
            if (target == null) {
                continue;
            }
            for (FlowScriptRefScanner.Slot slot : FlowScriptRefScanner.scan(target)) {
                FlowScriptRef ref = slot.ref();
                if (ref == null) {
                    continue;
                }
                slots.add(slot);
                if (ref.key() == null || ref.key().isBlank()) {
                    continue;
                }
                String currentType = slot.metaType();
                String previousType = scriptTypes.putIfAbsent(ref.key(), currentType);
                if (previousType != null && currentType != null && !previousType.equals(currentType)) {
                    throw WorkflowTransferException.invalidSchema(
                            String.format("Script key %s is referenced by both %s and %s",
                                    ref.key(), previousType, currentType));
                }
            }
        }

        Set<String> referencedKeys = new LinkedHashSet<>(scriptTypes.keySet());
        Set<String> unreferencedKeys = new LinkedHashSet<>(contents.keySet());
        unreferencedKeys.removeAll(referencedKeys);
        if (!unreferencedKeys.isEmpty()) {
            throw WorkflowTransferException.invalidSchema(
                    String.format("groovyScripts contains unreferenced keys: %s", unreferencedKeys));
        }

        Map<String, FlowScriptRef> rebuilt = new LinkedHashMap<>();
        Map<String, String> keyMapping = new LinkedHashMap<>();
        List<String> createdKeys = new ArrayList<>();
        try {
            for (FlowScriptRefScanner.Slot slot : slots) {
                FlowScriptRef ref = slot.ref();
                String oldKey = ref.key();
                String content = resolveContent(oldKey, ref, contents);
                if (content == null || content.isBlank()) {
                    continue;
                }
                String identity = oldKey == null || oldKey.isBlank()
                        ? "slot:" + slot.describe()
                        : "key:" + oldKey;
                FlowScriptRef rebuiltRef = rebuilt.get(identity);
                if (rebuiltRef == null) {
                    String metaType = slot.metaType();
                    rebuiltRef = FlowScriptGatewayContext.getInstance().repository()
                            .save(metaType, FlowScriptRef.of(content));
                    createdKeys.add(rebuiltRef.key());
                    rebuilt.put(identity, rebuiltRef);
                    if (oldKey != null && !oldKey.isBlank()) {
                        keyMapping.put(oldKey, rebuiltRef.key());
                    }
                }
                slot.write(FlowScriptRef.of(rebuiltRef.key(), rebuiltRef.content()));
            }
            return keyMapping;
        } catch (RuntimeException exception) {
            for (String key : createdKeys) {
                try {
                    FlowScriptGatewayContext.getInstance().repository().deleteByKeys(List.of(key));
                } catch (RuntimeException ignore) {
                    // 回滚失败不掩盖原始异常
                }
            }
            throw exception;
        }
    }

    private String resolveContent(String key, FlowScriptRef ref, Map<String, String> contents) {
        if (key != null && !key.isBlank()) {
            String content = contents.get(key);
            if (content != null && !content.isBlank()) {
                return content;
            }
        }
        if (ref.content() != null && !ref.content().isBlank()) {
            return ref.content();
        }
        if (FlowScriptJsonContext.getInstance().looksLikeInlineScript(key)) {
            return key;
        }
        if (key != null && !key.isBlank()) {
            // 兼容同环境导入的旧 key-only 文件；跨环境缺正文时明确失败。
            FlowScriptRef existing = FlowScriptGatewayContext.getInstance().repository().load(key);
            if (existing != null && existing.content() != null && !existing.content().isBlank()) {
                return existing.content();
            }
            throw WorkflowTransferException.scriptNotFound(key);
        }
        return null;
    }

    private String contentOf(FlowScriptRef ref, String owner) {
        if (ref.content() != null && !ref.content().isBlank()) {
            return ref.content();
        }
        return FlowScriptJsonContext.getInstance().resolveContent(ref.key(), owner);
    }
}
