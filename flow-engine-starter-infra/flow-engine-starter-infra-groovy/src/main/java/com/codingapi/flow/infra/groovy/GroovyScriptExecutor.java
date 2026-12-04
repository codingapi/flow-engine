package com.codingapi.flow.infra.groovy;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.springboot.script.GroovyScript;
import com.codingapi.springboot.script.cache.GroovyScriptCacheContext;

import java.util.Map;

/**
 * {@link IScriptExecutor} 的 Groovy 实现（issue #316）。
 * <p>
 * 脚本引擎的构造、编译与执行全部留在本模块；framework 只依赖端口接口。
 * 用法：由 {@code AutoConfiguration} 注册为 Bean，starter 注入到
 * {@code FlowScriptRuntimeContext} 后生效。
 * <p>
 * 注意：{@link #executeContent} 中「按快照正文构造脚本对象」的规则与
 * {@code FlowScriptRuntimeContext#getGroovyScript} 存量通道一致，待脚本定义侧的
 * 类型抽象完成后收敛为唯一真源；当前重复由 framework 与 infra 两侧用例共同守护。
 */
public class GroovyScriptExecutor implements IScriptExecutor {

    @Override
    public <T> T execute(String scriptKey, Map<String, Object> binds, Object... args) {
        GroovyScript script = GroovyScriptCacheContext.getInstance().getGroovyScript(scriptKey);
        if (script == null) {
            throw FlowStateException.scriptNotFound(scriptKey);
        }
        // 必须选中 invoke(Map, Object...) 重载，$bind 才是绑定变量而不是位置参数
        return script.invoke(binds, args);
    }

    @Override
    public <T> T executeContent(String scriptKey, String scriptContent,
                                Map<String, Object> binds, Object... args) {
        GroovyScript cached = GroovyScriptCacheContext.getInstance().getGroovyScript(scriptKey);
        GroovyScript.Builder builder = GroovyScript.builder(scriptKey)
                .script(scriptContent)
                .method(cached != null && cached.getMethod() != null ? cached.getMethod() : "run");
        if (cached != null) {
            builder.returnType(cached.getReturnType())
                    .typeOne(cached.getTypeOne())
                    .typeTwo(cached.getTypeTwo())
                    .binds(cached.getBinds())
                    .requests(cached.getRequests());
        }
        return builder.build().invoke(binds, args);
    }

    @Override
    public String getScript(String scriptKey) {
        GroovyScript script = GroovyScriptCacheContext.getInstance().getGroovyScript(scriptKey);
        if (script == null) {
            throw FlowStateException.scriptNotFound(scriptKey);
        }
        return script.getScript();
    }
}
