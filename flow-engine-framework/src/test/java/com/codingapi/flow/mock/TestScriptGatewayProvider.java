package com.codingapi.flow.mock;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.exception.WorkflowTransferException;
import com.codingapi.flow.gateway.IScriptEditor;
import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.flow.gateway.IScriptGatewayProvider;
import com.codingapi.flow.gateway.IScriptResolver;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import com.codingapi.springboot.script.GroovyScript;
import com.codingapi.springboot.script.cache.GroovyScriptCacheContext;
import com.codingapi.springboot.script.repository.GroovyScriptRepositoryContext;
import com.codingapi.springboot.script.temp.TempGroovyScriptContext;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * framework 集成测试用的真实 Groovy 实现。
 * <p>
 * 仅存在于 test 源码，由 ServiceLoader 发现；发布产物不包含任何脚本引擎实现。
 * key 与内联正文两种引用形态都支持，覆盖历史数据与默认脚本。
 */
public class TestScriptGatewayProvider implements IScriptGatewayProvider,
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

    private static boolean isInline(String ref) {
        return ref != null && (ref.contains("def run") || ref.contains("\n") || ref.contains("\r"));
    }

    private static GroovyScript buildInline(String content) {
        return GroovyScript.builder("inline-" + Integer.toHexString(content.hashCode()))
                .script(content)
                .method("run")
                .build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T execute(String ref, Map<String, Object> binds, Object... args) {
        if (isInline(ref)) {
            return (T) buildInline(ref).invoke(binds, args);
        }
        GroovyScript cached = GroovyScriptCacheContext.getInstance().getGroovyScript(ref);
        if (cached == null) {
            throw FlowStateException.scriptNotFound(ref);
        }
        return (T) cached.invoke(binds, args);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T executeContent(String ref, String content, Map<String, Object> binds, Object... args) {
        GroovyScript cached = isInline(ref) ? null
                : GroovyScriptCacheContext.getInstance().getGroovyScript(ref);
        GroovyScript.Builder builder = GroovyScript.builder(ref)
                .script(content)
                .method(cached != null && cached.getMethod() != null ? cached.getMethod() : "run");
        if (cached != null) {
            builder.returnType(cached.getReturnType())
                    .typeOne(cached.getTypeOne())
                    .typeTwo(cached.getTypeTwo())
                    .binds(cached.getBinds())
                    .requests(cached.getRequests());
        }
        return (T) builder.build().invoke(binds, args);
    }

    @Override
    public String getScript(String ref) {
        if (isInline(ref)) {
            return ref;
        }
        GroovyScript cached = GroovyScriptCacheContext.getInstance().getGroovyScript(ref);
        if (cached == null) {
            throw FlowStateException.scriptNotFound(ref);
        }
        return cached.getScript();
    }

    @Override
    public String resolve(String ref) {
        return getScript(ref);
    }

    @Override
    public Map<String, String> snapshot(Collection<String> refs) {
        Map<String, String> scripts = new LinkedHashMap<>();
        for (String ref : refs) {
            if (isInline(ref)) {
                continue;
            }
            GroovyScript cached = GroovyScriptCacheContext.getInstance().getGroovyScript(ref);
            if (cached != null && cached.getScript() != null) {
                scripts.put(ref, cached.getScript());
            }
        }
        return scripts;
    }

    @Override
    public Map<String, String> export(Collection<String> refs) {
        Map<String, String> scripts = new LinkedHashMap<>();
        for (String ref : refs) {
            String content = contentForImport(ref);
            if (content == null) {
                throw WorkflowTransferException.scriptNotFound(ref);
            }
            scripts.put(ref, content);
        }
        return scripts;
    }

    @Override
    public void onSave(Collection<String> refs) {
        for (String ref : refs) {
            if (isInline(ref)) {
                continue;
            }
            GroovyScript temp = TempGroovyScriptContext.getInstance().getGroovyScript(ref);
            if (temp != null) {
                temp.save();
            }
        }
    }

    @Override
    public String onVersionCopy(String ref) {
        if (isInline(ref)) {
            return ref;
        }
        GroovyScript current = GroovyScriptCacheContext.getInstance().getGroovyScript(ref);
        if (current == null) {
            throw FlowStateException.scriptNotFound(ref);
        }
        GroovyScript latest = current.copy(FlowIDGeneratorGatewayContext.getInstance().generateFlowScriptKey());
        latest.save();
        return latest.getKey();
    }

    @Override
    public void onDelete(Collection<String> refs) {
        for (String ref : refs) {
            if (isInline(ref)) {
                continue;
            }
            GroovyScriptRepositoryContext.getInstance().delete(ref);
            GroovyScriptCacheContext.getInstance().remove(ref);
        }
    }

    @Override
    public String normalize(String ref, String scriptType) {
        if (!isInline(ref)) {
            return ref;
        }
        return create(scriptType, ref).getKey();
    }

    @Override
    public Map<String, String> onImport(Map<String, String> contents, Map<String, String> refTypes) {
        Map<String, String> mapping = new LinkedHashMap<>();
        Map<String, GroovyScript> rebuilt = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, String> entry : contents.entrySet()) {
                String oldRef = entry.getKey();
                String content = entry.getValue() != null ? entry.getValue() : contentForImport(oldRef);
                GroovyScript script = create(refTypes.get(oldRef), content);
                rebuilt.put(oldRef, script);
                mapping.put(oldRef, script.getKey());
            }
            rebuilt.values().forEach(GroovyScript::save);
            return mapping;
        } catch (RuntimeException exception) {
            rebuilt.values().forEach(GroovyScript::remove);
            throw exception;
        }
    }

    private String contentForImport(String ref) {
        if (isInline(ref)) {
            return ref;
        }
        GroovyScript cached = GroovyScriptCacheContext.getInstance().getGroovyScript(ref);
        if (cached != null && cached.getScript() != null) {
            return cached.getScript();
        }
        throw WorkflowTransferException.scriptNotFound(ref);
    }

    private GroovyScript create(String type, String content) {
        if (type == null) {
            throw WorkflowTransferException.scriptTypeUnsupported("null");
        }
        return switch (type) {
            case "RouterNodeScript" -> FlowGroovyScriptFactory.createRouterScript(content);
            case "NodeTitleScript" -> FlowGroovyScriptFactory.createNodeTitleScript(content);
            case "ConditionScript" -> FlowGroovyScriptFactory.createConditionScript(content);
            case "TriggerScript" -> FlowGroovyScriptFactory.createTriggerScript(content);
            case "SubProcessScript" -> FlowGroovyScriptFactory.createSubProcessScript(content);
            case "SubProcessResultScript" -> FlowGroovyScriptFactory.createSubProcessResultScript(content);
            case "OperatorLoadScript" -> FlowGroovyScriptFactory.createOperatorLoadScript(content);
            case "OperatorMatchScript" -> FlowGroovyScriptFactory.createOperatorMatchScript(content);
            case "ErrorTriggerScript" -> FlowGroovyScriptFactory.createErrorTriggerScript(content);
            case "ActionDisplayScript" -> FlowGroovyScriptFactory.createActionDisplayScript(content);
            case "ActionCustomScript" -> FlowGroovyScriptFactory.createActionCustomScript(content);
            case "ActionRejectScript" -> FlowGroovyScriptFactory.createActionRejectScript(content);
            default -> throw WorkflowTransferException.scriptTypeUnsupported(type);
        };
    }
}
