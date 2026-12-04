package com.codingapi.flow.script.runtime;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.gateway.IScriptExecutor;
import com.codingapi.springboot.script.GroovyScript;
import com.codingapi.springboot.script.cache.GroovyScriptCacheContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本执行端口契约测试（issue #316）。
 * <p>
 * 目标：framework 只依赖 {@link IScriptExecutor} 端口执行脚本，具体实现可由 infra-groovy 注册替换；
 * 未注册端口时保持存量 Groovy 通道的行为不变，避免 framework 无 Spring 环境下的单测回归。
 */
class ScriptExecutorPortTest {

    private static final String KEY = "port-test-script-key";
    private static final String DESIGN_CONTENT = "def run(request){ return 'DESIGN' }";
    private static final String SNAPSHOT_CONTENT = "def run(request){ return 'SNAPSHOT' }";
    private static final Map<String, Object> BINDS = Map.of("$bind", "BIND");

    @AfterEach
    void tearDown() {
        FlowScriptRuntimeContext.getInstance().setScriptExecutor(null);
        FlowRuntimeScriptLocalCache.getInstance().clear();
        GroovyScriptCacheContext.getInstance().remove(KEY);
    }

    private void registerGlobalScript(String content) {
        GroovyScript script = GroovyScript.builder(KEY)
                .script(content)
                .method("run")
                .returnType(String.class)
                .build();
        GroovyScriptCacheContext.getInstance().cache(script);
    }

    /** 记录调用轨迹的假执行器，用于证明 framework 确实把执行委托给了端口。 */
    private static class RecordingExecutor implements IScriptExecutor {

        private String executedKey;
        private Map<String, Object> executedBinds;
        private Object[] executedArgs;
        private String contentKey;
        private String content;
        private String readKey;

        @Override
        @SuppressWarnings("unchecked")
        public <T> T execute(String scriptKey, Map<String, Object> binds, Object... args) {
            this.executedKey = scriptKey;
            this.executedBinds = binds;
            this.executedArgs = args;
            return (T) "FROM_PORT";
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T executeContent(String scriptKey, String scriptContent,
                                   Map<String, Object> binds, Object... args) {
            this.contentKey = scriptKey;
            this.content = scriptContent;
            this.executedBinds = binds;
            this.executedArgs = args;
            return (T) "FROM_PORT_SNAPSHOT";
        }

        @Override
        public String getScript(String scriptKey) {
            this.readKey = scriptKey;
            return DESIGN_CONTENT;
        }
    }

    @Test
    void should_delegate_execute_to_registered_port() {
        // given 注册了脚本执行端口
        RecordingExecutor executor = new RecordingExecutor();
        FlowScriptRuntimeContext.getInstance().setScriptExecutor(executor);

        // when
        String result = FlowScriptRuntimeContext.getInstance().execute(KEY, BINDS, "request");

        // then 由端口执行，framework 不再直接触碰脚本引擎
        assertEquals("FROM_PORT", result);
        assertEquals(KEY, executor.executedKey);
        assertEquals("BIND", executor.executedBinds.get("$bind"),
                "绑定变量应与位置参数分开传递给实现");
        assertEquals("request", executor.executedArgs[0],
                "位置参数中不应混入 $bind");
        assertNull(executor.contentKey, "无运行时快照时不应调用按内容执行");
    }

    @Test
    void should_pass_runtime_snapshot_content_to_registered_port() {
        // given 运行态存在脚本快照
        RecordingExecutor executor = new RecordingExecutor();
        FlowScriptRuntimeContext.getInstance().setScriptExecutor(executor);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, SNAPSHOT_CONTENT));

        // when
        String result = FlowScriptRuntimeContext.getInstance().execute(KEY, BINDS, "request");

        // then 快照内容由 framework 判定并交给端口，业务语义不落到实现层
        assertEquals("FROM_PORT_SNAPSHOT", result);
        assertEquals(KEY, executor.contentKey);
        assertEquals(SNAPSHOT_CONTENT, executor.content);
        assertNull(executor.executedKey, "存在快照时不应再按 key 执行设计态脚本");
    }

    @Test
    void should_delegate_script_reading_to_registered_port() {
        // given
        RecordingExecutor executor = new RecordingExecutor();
        FlowScriptRuntimeContext.getInstance().setScriptExecutor(executor);

        // when
        String script = FlowScriptRuntimeContext.getInstance().getScript(KEY);

        // then
        assertEquals(DESIGN_CONTENT, script);
        assertEquals(KEY, executor.readKey);
    }

    @Test
    void should_fallback_to_legacy_channel_when_no_port_registered() {
        // given 未注册端口，且脚本已在全局缓存中（framework 单测的典型形态）
        registerGlobalScript(DESIGN_CONTENT);

        // when
        String result = FlowScriptRuntimeContext.getInstance().execute(KEY, BINDS, "request");

        // then 行为与存量通道完全一致
        assertEquals("DESIGN", result);
    }

    @Test
    void should_keep_snapshot_isolation_in_legacy_channel() {
        // given 未注册端口，运行态固化了旧脚本
        registerGlobalScript(DESIGN_CONTENT);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, SNAPSHOT_CONTENT));

        // when
        String result = FlowScriptRuntimeContext.getInstance().execute(KEY, BINDS, "request");

        // then 存量通道的运行时隔离语义保持不变
        assertEquals("SNAPSHOT", result);
    }

    @Test
    void should_throw_clear_exception_when_script_missing_in_legacy_channel() {
        // given 未注册端口且脚本不存在
        String missingKey = "missing-port-script-" + System.nanoTime();

        // when / then
        FlowStateException exception = assertThrows(FlowStateException.class,
                () -> FlowScriptRuntimeContext.getInstance().execute(missingKey, Map.of(), "request"));
        assertTrue(exception.getMessage().contains(missingKey));
    }
}
