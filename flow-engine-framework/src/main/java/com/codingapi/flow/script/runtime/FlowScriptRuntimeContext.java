package com.codingapi.flow.script.runtime;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.springboot.script.GroovyScript;
import com.codingapi.springboot.script.cache.GroovyScriptCacheContext;

import java.util.Map;

/**
 * 流程运行时脚本入口。
 * <p>
 * 脚本统一获取入口，用于隔离流程设计阶段与运行时：
 * <ul>
 *     <li>运行态(线程缓存中存在当前运行时的脚本快照)：优先使用快照内容构造一个
 *     独立的脚本对象返回，不会修改全局缓存中的脚本对象，从而避免设计期修改污染在途流程。</li>
 *     <li>非运行态(无运行时快照)：直接返回全局脚本缓存中的脚本对象，代理逻辑不干预，
 *     行为与原有实现完全一致。</li>
 * </ul>
 * 说明：脚本编译产物缓存以脚本内容的 SHA256 为键，因此使用同一脚本key执行快照内容
 * 时会按内容独立编译缓存，与设计期修改后的新内容互不串扰。
 * <p>
 * issue #316 起，执行脚本统一走 {@link #execute(String, Map, Object...)}：
 * <pre>{@code
 * String nodeId = FlowScriptRuntimeContext.getInstance().execute(scriptKey, binds, request);
 * }</pre>
 * 已注册 {@link IScriptExecutor} 时由端口（infra-groovy）执行；未注册时回退到本类的存量
 * Groovy 通道，保证 framework 无 Spring 环境下的行为不变。{@link #getGroovyScript(String)}
 * 作为存量入口保留，待脚本定义侧的类型抽象完成后再收敛。
 */
public class FlowScriptRuntimeContext {

    private final static FlowScriptRuntimeContext instance = new FlowScriptRuntimeContext();

    public static FlowScriptRuntimeContext getInstance() {
        return instance;
    }

    /**
     * 脚本执行端口。进程内唯一，由 starter 在启动时注入；{@code null} 表示走存量通道。
     */
    private volatile IScriptExecutor scriptExecutor;

    /**
     * 注册脚本执行端口。传入 {@code null} 可恢复为存量通道（测试清理用）。
     *
     * @param scriptExecutor 脚本执行实现
     */
    public void setScriptExecutor(IScriptExecutor scriptExecutor) {
        this.scriptExecutor = scriptExecutor;
    }

    /**
     * 执行脚本。运行时快照的判定在此统一完成，实现层只负责按 key 或按正文执行。
     *
     * @param key   脚本key
     * @param binds 绑定变量（如 {@code $bind}），不作为脚本方法的位置参数
     * @param args  脚本方法的位置参数
     * @param <T>   返回值类型
     * @return 脚本执行结果
     */
    @SuppressWarnings("unchecked")
    public <T> T execute(String key, Map<String, Object> binds, Object... args) {
        String snapshot = FlowRuntimeScriptLocalCache.getInstance().get(key);
        IScriptExecutor executor = this.scriptExecutor;
        if (executor != null) {
            return snapshot != null
                    ? executor.executeContent(key, snapshot, binds, args)
                    : executor.execute(key, binds, args);
        }
        // 端口未注册：沿用存量 Groovy 通道，getGroovyScript 内部已处理运行时快照。
        // 必须选中 invoke(Map, Object...) 重载，$bind 才是绑定变量而不是位置参数。
        return (T) getGroovyScript(key).invoke(binds, args);
    }

    /**
     * 读取脚本正文。运行态优先返回快照正文，避免设计期修改污染在途流程。
     *
     * @param key 脚本key
     * @return 脚本正文
     */
    public String getScript(String key) {
        String snapshot = FlowRuntimeScriptLocalCache.getInstance().get(key);
        if (snapshot != null) {
            return snapshot;
        }
        IScriptExecutor executor = this.scriptExecutor;
        if (executor != null) {
            return executor.getScript(key);
        }
        return getGroovyScript(key).getScript();
    }

    /**
     * 获取脚本对象。运行时优先使用快照内容，否则走全局脚本缓存。
     *
     * @param key 脚本key
     * @return 脚本对象
     */
    public GroovyScript getGroovyScript(String key) {
        GroovyScript cached = GroovyScriptCacheContext.getInstance().getGroovyScript(key);
        String snapshot = FlowRuntimeScriptLocalCache.getInstance().get(key);
        if (cached == null && snapshot == null) {
            // 全局缓存、临时缓存、持久化仓储与运行时快照均找不到脚本，
            // 直接抛出明确异常，避免调用方在 invoke 处出现难以定位的空指针
            throw FlowStateException.scriptNotFound(key);
        }
        if (snapshot == null) {
            // 非运行态：不干预，返回全局缓存中的脚本对象
            return cached;
        }
        // 运行态：使用运行时快照内容构造独立脚本对象，不修改全局缓存对象
        GroovyScript.Builder builder = GroovyScript.builder(key)
                .script(snapshot)
                .method(cached != null && cached.getMethod() != null ? cached.getMethod() : "run");
        if (cached != null) {
            builder.returnType(cached.getReturnType())
                    .typeOne(cached.getTypeOne())
                    .typeTwo(cached.getTypeTwo())
                    .binds(cached.getBinds())
                    .requests(cached.getRequests());
        }
        return builder.build();
    }
}
