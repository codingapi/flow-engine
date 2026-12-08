package com.codingapi.flow.script.ref;

import com.alibaba.fastjson.JSON;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.TestScriptSupport;
import com.codingapi.flow.script.ref.FlowScriptRef;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本 JSON 边界：持久化视图只写 key，设计/传输视图写 {key, content}；
 * 反序列化兼容历史内联正文与裸 key，缺正文 fail-fast。
 */
class FlowScriptJsonContextTest {

    private static final String KEY = "123456789012345678";
    private static final String CONTENT = "def run(request){return 'ok'}";

    private final FlowScriptJsonContext context = FlowScriptJsonContext.getInstance();

    @Test
    void should_write_key_in_persistence_view() {
        assertEquals(KEY, context.toJsonValue(FlowScriptRef.of(KEY, CONTENT), "test#script"));
    }

    @Test
    void should_write_ref_object_in_design_view_and_serialize_without_fastjson_pitfall() {
        Object value = context.withRef(() -> context.toJsonValue(FlowScriptRef.of(KEY, CONTENT), "test#script"));

        assertTrue(value instanceof Map<?, ?>);
        Map<?, ?> ref = (Map<?, ?>) value;
        assertEquals(KEY, ref.get("key"));
        assertEquals(CONTENT, ref.get("content"));

        String json = JSON.toJSONString(ref);
        assertTrue(json.contains("\"key\""), "设计器 JSON 必须包含 key");
        assertTrue(json.contains("\"content\""), "设计器 JSON 必须包含 content");
        assertTrue(!json.contains("\"new\""), "禁止直接序列化 FlowScriptRef（会得到 {\"new\":false}）");
    }

    @Test
    void should_fallback_to_content_for_unsaved_script_in_memory_serialization() {
        assertEquals(CONTENT, context.toJsonValue(FlowScriptRef.of(CONTENT), "test#script"));
    }

    @Test
    void should_parse_legacy_inline_content() {
        FlowScriptRef ref = context.fromJson(FlowScriptTypes.CONDITION, CONTENT, "test#script");

        assertNotNull(ref);
        assertNull(ref.key());
        assertEquals(CONTENT, ref.content());
    }

    @Test
    void should_parse_ref_object_with_content() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("key", KEY);
        raw.put("content", CONTENT);

        FlowScriptRef ref = context.fromJson(FlowScriptTypes.CONDITION, raw, "test#script");

        assertNotNull(ref);
        assertEquals(KEY, ref.key());
        assertEquals(CONTENT, ref.content());
    }

    @Test
    void should_load_content_for_key_only_json_from_script_store() {
        TestScriptSupport.ensure();
        TestScriptSupport.repository().save(FlowScriptTypes.CONDITION, FlowScriptRef.of(KEY, CONTENT));

        FlowScriptRef ref = context.fromJson(FlowScriptTypes.CONDITION, KEY, "test#script");

        assertNotNull(ref);
        assertEquals(KEY, ref.key());
        assertEquals(CONTENT, ref.content());
    }

    @Test
    void should_fill_content_for_key_only_ref_in_design_view() {
        TestScriptSupport.ensure();
        TestScriptSupport.repository().save(FlowScriptTypes.CONDITION, FlowScriptRef.of(KEY, CONTENT));

        Object value = context.withRef(() -> context.toJsonValue(
                FlowScriptRef.of(KEY, null), "test#script"));

        assertTrue(value instanceof Map<?, ?>);
        assertEquals(CONTENT, ((Map<?, ?>) value).get("content"),
                "REF 视图遇到 key-only ref 必须回填正文");
    }

    @Test
    void should_fail_fast_in_design_view_when_key_content_missing() {
        String missing = "missing-design-" + System.nanoTime();

        assertThrows(FlowStateException.class, () -> context.withRef(() -> context.toJsonValue(
                FlowScriptRef.of(missing, null), "test#script")));
    }

    @Test
    void should_fail_fast_when_key_content_missing() {
        String missing = "missing-ref-" + System.nanoTime();

        FlowStateException exception = assertThrows(FlowStateException.class,
                () -> context.fromJson(FlowScriptTypes.CONDITION, missing, "test#script"));
        assertTrue(exception.getMessage().contains(missing));
    }

    @Test
    void should_defer_legacy_key_content_to_save_or_execute() {
        FlowScriptRef ref = context.fromLegacyString(FlowScriptTypes.CONDITION, KEY, "test#script");

        assertNotNull(ref);
        assertEquals(KEY, ref.key());
        assertNull(ref.content());
    }
}
