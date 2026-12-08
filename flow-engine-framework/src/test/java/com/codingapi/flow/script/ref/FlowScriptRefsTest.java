package com.codingapi.flow.script.ref;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.TestScriptSupport;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流程脚本生命周期：批量保存、key-only 正文保护、共享引用拒绝、版本复制换 key。
 */
class FlowScriptRefsTest {

    static class Graph {
        @GroovyScript(type = FlowScriptTypes.CONDITION, mode = ScriptMode.REF)
        private FlowScriptRef script;

        Graph(FlowScriptRef script) {
            this.script = script;
        }
    }

    static class TwoSlotGraph {
        @GroovyScript(type = FlowScriptTypes.CONDITION, mode = ScriptMode.REF)
        private FlowScriptRef first;

        @GroovyScript(type = FlowScriptTypes.ROUTER, mode = ScriptMode.REF)
        private FlowScriptRef second;

        TwoSlotGraph(FlowScriptRef first, FlowScriptRef second) {
            this.first = first;
            this.second = second;
        }
    }

    @Test
    void should_save_new_script_and_bind_18_digit_key() {
        TestScriptSupport.ensure();
        Graph graph = new Graph(FlowScriptRef.of("def run(request){return true}"));

        FlowScriptRefs.save(graph);

        assertNotNull(graph.script.key());
        assertTrue(graph.script.key().matches("[A-Za-z0-9]{18}"), "流程脚本 key 必须保持 18 位字符");
        assertEquals("def run(request){return true}",
                TestScriptSupport.repository().load(graph.script.key()).content());
    }

    @Test
    void should_fill_content_for_key_only_ref_instead_of_wiping_it() {
        TestScriptSupport.ensure();
        FlowScriptRef saved = TestScriptSupport.repository()
                .save(FlowScriptTypes.CONDITION, FlowScriptRef.of("def run(request){return 'keep'}"));

        Graph graph = new Graph(FlowScriptRef.of(saved.key(), null));

        FlowScriptRefs.save(graph);

        assertEquals("def run(request){return 'keep'}",
                TestScriptSupport.repository().load(saved.key()).content());
    }

    @Test
    void should_fail_fast_when_existing_key_content_missing() {
        TestScriptSupport.ensure();
        String missing = "missing-save-" + System.nanoTime();
        Graph graph = new Graph(FlowScriptRef.of(missing, null));

        FlowStateException exception = assertThrows(FlowStateException.class,
                () -> FlowScriptRefs.save(graph));
        assertTrue(exception.getMessage().contains(missing));
    }

    @Test
    void should_reject_shared_ref_instance() {
        TestScriptSupport.ensure();
        FlowScriptRef shared = FlowScriptRef.of("def run(request){return true}");
        TwoSlotGraph graph = new TwoSlotGraph(shared, shared);

        assertThrows(FlowStateException.class, () -> FlowScriptRefs.save(graph));
    }

    @Test
    void should_copy_for_new_version_with_new_keys_and_keep_old_rows() {
        TestScriptSupport.ensure();
        Graph graph = new Graph(FlowScriptRef.of("def run(request){return 'v1'}"));
        FlowScriptRefs.save(graph);
        String oldKey = graph.script.key();

        int copied = FlowScriptRefs.copyForNewVersion(graph);

        assertEquals(1, copied);
        assertNotNull(graph.script.key());
        assertNotEquals(oldKey, graph.script.key(), "新版本必须换新 key");
        assertEquals("def run(request){return 'v1'}",
                TestScriptSupport.repository().load(oldKey).content(), "旧版本脚本行必须保留");
        assertEquals("def run(request){return 'v1'}",
                TestScriptSupport.repository().load(graph.script.key()).content());
    }

    @Test
    void should_materialize_drafts_for_key_view() {
        TestScriptSupport.ensure();
        Graph graph = new Graph(FlowScriptRef.of("def run(request){return true}"));

        int materialized = FlowScriptRefs.materializeDrafts(graph);

        assertEquals(1, materialized);
        assertNotNull(graph.script.key());
        assertEquals("def run(request){return true}",
                TestScriptSupport.repository().load(graph.script.key()).content());
        assertEquals(0, FlowScriptRefs.materializeDrafts(graph), "已有 key 的脚本不重复物化");
    }

    @Test
    void should_collect_snapshot_and_keys() {
        TestScriptSupport.ensure();
        Graph graph = new Graph(FlowScriptRef.of("def run(request){return 1}"));
        FlowScriptRefs.save(graph);

        Map<String, String> snapshot = FlowScriptRefs.snapshot(graph);

        assertEquals(1, snapshot.size());
        assertEquals(graph.script.content(), snapshot.get(graph.script.key()));
        assertTrue(FlowScriptRefs.keys(graph).contains(graph.script.key()));
        assertEquals(1, FlowScriptRefs.count(graph));
    }
}
