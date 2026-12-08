package com.codingapi.flow.script.runtime;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.context.ScriptKeyRefContext;
import com.codingapi.script.domain.ScriptKeyRef;
import com.codingapi.script.executor.ScriptExecutor;
import com.codingapi.script.executor.ScriptGateway;
import lombok.Getter;

import java.util.Map;

/**
 * 流程运行时脚本代理：按「类型元数据 + 正文」执行，优先使用运行时快照。
 * <p>
 * 与旧实现的差别：
 * <ul>
 *     <li>业务对象持 {@link ScriptKeyRef}，正文已经在手上；执行不再依赖全局脚本缓存里的
 *     {@code GroovyScript} 大对象；</li>
 *     <li>运行态优先使用 {@link FlowRuntimeScriptLocalCache} 中当前流程版本的快照正文，
 *     设计期修改脚本不会污染在途流程；</li>
 *     <li>方法名/返回类型/出入参来自 {@link FlowScriptTypes} 的元数据，不寄生在脚本行上。</li>
 * </ul>
 * 编译产物按正文 SHA256 缓存，快照正文与设计期正文各自独立编译，互不串扰。
 */
public class FlowScriptRuntimeContext {

    @Getter
    private final static FlowScriptRuntimeContext instance = new FlowScriptRuntimeContext();

    private volatile ScriptGateway gateway = new ScriptExecutor();

    private FlowScriptRuntimeContext() {
    }

    /**
     * 替换执行器（单测或自定义编译缓存时使用）
     *
     * @param gateway 脚本执行端口
     */
    public void setGateway(ScriptGateway gateway) {
        if (gateway == null) {
            throw new IllegalArgumentException("ScriptGateway cannot be null");
        }
        this.gateway = gateway;
    }

    /**
     * 执行脚本引用。
     *
     * @param metaType 脚本类型，取值见 {@link FlowScriptTypes}
     * @param ref      脚本引用（可为 null，表示未配置脚本）
     * @param binds    绑定对象
     * @param args     主函数参数
     * @param <T>      返回类型
     * @return 脚本返回值；ref 为 null 时返回 null
     */
    @SuppressWarnings("unchecked")
    public <T> T invoke(String metaType, ScriptKeyRef ref, Map<String, Object> binds, Object... args) {
        if (ref == null) {
            return null;
        }
        FlowScriptTypes.ensureRegistered();
        String key = ref.key();
        String content = key == null ? null : FlowRuntimeScriptLocalCache.getInstance().get(key);
        if (isBlank(content)) {
            content = ref.content();
        }
        if (isBlank(content) && key != null) {
            ScriptKeyRef loaded = ScriptKeyRefContext.getInstance().load(key);
            if (loaded != null) {
                content = loaded.content();
            }
        }
        if (isBlank(content)) {
            throw FlowStateException.scriptNotFound(key == null ? "(script without key)" : key);
        }
        return gateway.invoke(metaType, content, binds, args);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
