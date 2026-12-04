package com.codingapi.flow.script.runtime;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.exception.FlowStateException;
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
 * 运行时脚本快照隔离。
 * <p>
 * 断言只针对脚本正文与执行结果，不再断言 framework 返回 Groovy 脚本引擎类型。
 */
class FlowScriptRuntimeContextTest {

    private static final String KEY = "test-script-key";
    private static final String NEW_CONTENT = "def run(request){ return 'NEW' }";
    private static final String OLD_CONTENT = "def run(request){ return 'OLD' }";

    @AfterEach
    void tearDown() {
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

    @Test
    void should_return_snapshot_content_when_runtime_cache_present() {
        registerGlobalScript(NEW_CONTENT);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, OLD_CONTENT));

        assertEquals(OLD_CONTENT, FlowScriptRuntimeContext.getInstance().getScript(KEY));
        assertEquals(NEW_CONTENT, GroovyScriptCacheContext.getInstance().getScript(KEY));
    }

    @Test
    void should_execute_snapshot_content_not_design_content() {
        registerGlobalScript(NEW_CONTENT);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, OLD_CONTENT));

        String runtimeResult = FlowScriptRuntimeContext.getInstance().execute(KEY, Map.of(), "request");
        FlowRuntimeScriptLocalCache.getInstance().clear();
        String designResult = FlowScriptRuntimeContext.getInstance().execute(KEY, Map.of(), "request");

        assertEquals("OLD", runtimeResult);
        assertEquals("NEW", designResult);
    }

    @Test
    void should_execute_snapshot_after_design_script_deleted() {
        registerGlobalScript(NEW_CONTENT);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, OLD_CONTENT));
        GroovyScriptCacheContext.getInstance().remove(KEY);

        assertEquals(OLD_CONTENT, FlowScriptRuntimeContext.getInstance().getScript(KEY));
        assertEquals("OLD", FlowScriptRuntimeContext.getInstance().execute(KEY, Map.of(), "request"));
    }

    @Test
    void should_return_global_script_when_no_runtime_cache() {
        registerGlobalScript(NEW_CONTENT);
        FlowRuntimeScriptLocalCache.getInstance().clear();

        assertEquals(NEW_CONTENT, FlowScriptRuntimeContext.getInstance().getScript(KEY));
    }

    @Test
    void should_execute_inline_script_content_without_storage() {
        assertEquals("OLD", FlowScriptRuntimeContext.getInstance()
                .execute(OLD_CONTENT, Map.of(), "request"));
        assertEquals(OLD_CONTENT, FlowScriptRuntimeContext.getInstance().getScript(OLD_CONTENT));
    }

    @Test
    void should_throw_clear_exception_when_script_missing_everywhere() {
        String missingKey = "missing-script-" + System.nanoTime();
        FlowRuntimeScriptLocalCache.getInstance().clear();

        FlowStateException exception = assertThrows(FlowStateException.class,
                () -> FlowScriptRuntimeContext.getInstance().getScript(missingKey));
        assertTrue(exception.getMessage().contains(missingKey),
                "异常信息应包含缺失的脚本引用，便于定位");
    }

    @Test
    void should_throw_clear_exception_when_runtime_snapshot_missing_key() {
        String missingKey = "missing-runtime-script-" + System.nanoTime();
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, OLD_CONTENT));

        assertThrows(FlowStateException.class,
                () -> FlowScriptRuntimeContext.getInstance().getScript(missingKey));
    }

    @Test
    void should_return_null_from_local_cache_when_not_set() {
        FlowRuntimeScriptLocalCache.getInstance().clear();
        assertNull(FlowRuntimeScriptLocalCache.getInstance().get(KEY));
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, "x"));
        FlowRuntimeScriptLocalCache.getInstance().set(null);
        assertNull(FlowRuntimeScriptLocalCache.getInstance().get(KEY));
    }
}
