package com.codingapi.flow.script.runtime;

import com.codingapi.flow.script.TestScriptSupport;
import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流程运行时脚本代理测试。
 * <p>
 * 验证：运行态优先使用运行时快照内容，设计态使用脚本表正文；
 * 快照优先不依赖业务对象上的正文是否是设计期最新值。
 */
class FlowScriptRuntimeContextTest {

    private static final String KEY = "123456789012345678";

    private static final String NEW_CONTENT = "def run(request){ return 'NEW' }";
    private static final String OLD_CONTENT = "def run(request){ return 'OLD' }";

    @AfterEach
    void tearDown() {
        FlowRuntimeScriptLocalCache.getInstance().clear();
        TestScriptSupport.repository().deleteByKeys(java.util.List.of(KEY));
    }

    private void registerScript(String content) {
        TestScriptSupport.repository().save(FlowScriptTypes.ROUTER, FlowScriptRef.of(KEY, content));
    }

    @Test
    void should_execute_snapshot_content_when_runtime_cache_present() {
        registerScript(NEW_CONTENT);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(KEY, OLD_CONTENT));

        String result = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ROUTER, FlowScriptRef.of(KEY, NEW_CONTENT), Map.of(), "request");

        assertEquals("OLD", result);
    }

    @Test
    void should_execute_design_content_when_no_runtime_cache() {
        registerScript(NEW_CONTENT);

        String result = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ROUTER, FlowScriptRef.of(KEY, NEW_CONTENT), Map.of(), "request");

        assertEquals("NEW", result);
    }

    @Test
    void should_load_content_from_script_store_when_ref_has_no_content() {
        registerScript(NEW_CONTENT);

        String result = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ROUTER, FlowScriptRef.of(KEY, null), Map.of(), "request");

        assertEquals("NEW", result);
    }

    @Test
    void should_throw_clear_exception_when_script_missing_everywhere() {
        String missingKey = "missing-script-" + System.nanoTime();

        FlowStateException exception = assertThrows(FlowStateException.class,
                () -> FlowScriptRuntimeContext.getInstance()
                        .invoke(FlowScriptTypes.ROUTER, FlowScriptRef.of(missingKey, null), Map.of(), "request"));
        assertTrue(exception.getMessage().contains(missingKey),
                "异常信息应包含缺失的脚本key，便于定位");
    }

    @Test
    void should_return_null_when_ref_is_null() {
        assertNull(FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ROUTER, null, Map.of(), "request"));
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
