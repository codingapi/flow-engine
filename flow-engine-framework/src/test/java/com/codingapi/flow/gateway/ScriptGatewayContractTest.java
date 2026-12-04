package com.codingapi.flow.gateway;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.script.node.ConditionScript;
import com.codingapi.flow.script.ref.ScriptRefFields;
import com.codingapi.flow.script.ref.ScriptRefScanner;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import com.codingapi.flow.service.WorkflowGroovyScriptUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本 Gateway 契约：framework 只依赖端口，不认识任何脚本引擎。
 */
class ScriptGatewayContractTest {

    private static final String REF = "script-ref-1";

    @AfterEach
    void tearDown() {
        FlowScriptGatewayContext.getInstance().clear();
        FlowRuntimeScriptLocalCache.getInstance().clear();
    }

    @Test
    void execute_should_delegate_to_registered_port() {
        FakeProvider fake = new FakeProvider();
        FlowScriptGatewayContext.getInstance().register(fake);

        Object result = FlowScriptRuntimeContext.getInstance().execute(REF, Map.of("$bind", "bind"), "request");

        assertEquals("FROM_PORT", result);
        assertEquals(REF, fake.executedRef);
        assertEquals("bind", fake.binds.get("$bind"));
        assertEquals("request", fake.args[0]);
        assertTrue(fake.contentRef == null, "无运行时快照时不应按正文执行");
    }

    @Test
    void runtime_snapshot_should_route_to_execute_content() {
        FakeProvider fake = new FakeProvider();
        FlowScriptGatewayContext.getInstance().register(fake);
        FlowRuntimeScriptLocalCache.getInstance().set(Map.of(REF, "def run(x){ 'SNAPSHOT' }"));

        Object result = FlowScriptRuntimeContext.getInstance().execute(REF, Map.of(), "request");

        assertEquals("FROM_PORT_CONTENT", result);
        assertEquals(REF, fake.contentRef);
        assertEquals("def run(x){ 'SNAPSHOT' }", fake.content);
    }

    @Test
    void scanner_should_read_and_update_script_refs() {
        ConditionScript script = new ConditionScript(REF);
        ScriptRefFields fields = ScriptRefScanner.scan(script);

        assertEquals(List.of(REF), fields.values());
        Map<String, String> mapping = fields.update(ref -> "new-" + ref);

        assertEquals("new-" + REF, script.getScript());
        assertEquals("new-" + REF, mapping.get(REF));
    }

    @Test
    void version_copy_should_be_decided_by_editor_port() {
        FakeProvider fake = new FakeProvider();
        FlowScriptGatewayContext.getInstance().register(fake);
        ConditionScript script = new ConditionScript(REF);

        WorkflowGroovyScriptUtils.resetScripts(script);

        assertEquals(List.of(REF), fake.copiedRefs);
        assertEquals("PORT_" + REF, script.getScript());
    }

    private static class FakeProvider implements IScriptGatewayProvider,
            IScriptExecutor, IScriptResolver, IScriptEditor {

        private String executedRef;
        private String contentRef;
        private String content;
        private Map<String, Object> binds;
        private Object[] args;
        private List<String> copiedRefs;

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

        @Override
        @SuppressWarnings("unchecked")
        public <T> T execute(String ref, Map<String, Object> binds, Object... args) {
            this.executedRef = ref;
            this.binds = binds;
            this.args = args;
            return (T) "FROM_PORT";
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T executeContent(String ref, String content, Map<String, Object> binds, Object... args) {
            this.contentRef = ref;
            this.content = content;
            this.args = args;
            return (T) "FROM_PORT_CONTENT";
        }

        @Override
        public String getScript(String ref) {
            return "CONTENT_OF_" + ref;
        }

        @Override
        public String resolve(String ref) {
            return getScript(ref);
        }

        @Override
        public Map<String, String> snapshot(Collection<String> refs) {
            return Collections.emptyMap();
        }

        @Override
        public Map<String, String> export(Collection<String> refs) {
            return new LinkedHashMap<>();
        }

        @Override
        public void onSave(Collection<String> refs) {
        }

        @Override
        public String onVersionCopy(String ref) {
            if (copiedRefs == null) {
                copiedRefs = new java.util.ArrayList<>();
            }
            copiedRefs.add(ref);
            return "PORT_" + ref;
        }

        @Override
        public void onDelete(Collection<String> refs) {
        }

        @Override
        public String normalize(String ref, String scriptType) {
            return ref;
        }

        @Override
        public Map<String, String> onImport(Map<String, String> contents, Map<String, String> refTypes) {
            return Collections.emptyMap();
        }
    }
}
