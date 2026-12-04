package com.codingapi.flow.infra.groovy;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 两种脚本引用形态：key 与正文。
 */
class ScriptReferenceModeTest {

    private static final String INLINE = "def run(request){ return 'INLINE' }";

    @Test
    void inline_mode_should_execute_content_without_any_storage() {
        InlineScriptGatewayProvider provider = new InlineScriptGatewayProvider();

        assertEquals("INLINE", provider.execute(INLINE, Map.of(), "request"));
        assertEquals(INLINE, provider.getScript(INLINE));
        assertEquals(INLINE, provider.resolve(INLINE));
    }

    @Test
    void inline_mode_lifecycle_should_be_no_op() {
        InlineScriptGatewayProvider provider = new InlineScriptGatewayProvider();

        assertTrue(provider.snapshot(List.of(INLINE)).isEmpty(), "定义自固化时不应生成运行时快照");
        assertEquals(Map.of(INLINE, INLINE), provider.export(List.of(INLINE)));
        assertEquals(INLINE, provider.onVersionCopy(INLINE), "版本复制不应改写正文引用");
        assertEquals(INLINE, provider.normalize(INLINE, "ConditionScript"), "不应把正文强制转成 key");
        assertTrue(provider.onImport(Map.of(INLINE, INLINE), Map.of(INLINE, "ConditionScript")).isEmpty());
        provider.onSave(List.of(INLINE));
        provider.onDelete(List.of(INLINE));
    }

    @Test
    void key_mode_should_accept_inline_content_for_default_scripts() {
        KeyModeScriptGatewayProvider provider = new KeyModeScriptGatewayProvider();

        assertEquals("INLINE", provider.execute(INLINE, Collections.emptyMap(), "request"));
        assertEquals(INLINE, provider.getScript(INLINE));
        assertTrue(provider.snapshot(List.of(INLINE)).isEmpty(), "内联正文无需快照");
    }
}
