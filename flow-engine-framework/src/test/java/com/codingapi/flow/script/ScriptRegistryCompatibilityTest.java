package com.codingapi.flow.script;

import com.codingapi.flow.script.node.ConditionScript;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.ref.FlowScriptRefs;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.registry.DefaultScriptRegistry;
import com.codingapi.flow.script.registry.IScriptRegistry;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 0.4.0 兼容：旧自定义 IScriptRegistry 可能返回脚本 key 而不是正文。
 * 默认脚本构造必须同时接受「正文」与「裸 key」，裸 key 在保存/执行阶段回填正文。
 */
class ScriptRegistryCompatibilityTest {

    private static final String CONTENT = "def run(request){ return true }";

    @Test
    void should_accept_legacy_registry_returning_key() {
        TestScriptSupport.ensure();
        FlowScriptRef saved = TestScriptSupport.repository()
                .save(FlowScriptTypes.CONDITION, FlowScriptRef.of(CONTENT));
        IScriptRegistry original = ScriptRegistryContext.getInstance().getRegistry();
        try {
            ScriptRegistryContext.getInstance().setRegistry(new DefaultScriptRegistry() {
                @Override
                public String getConditionScript() {
                    return saved.key();
                }
            });

            ConditionScript script = ConditionScript.defaultScript();

            assertNotNull(script.getScript().key());
            assertEquals(saved.key(), script.getScript().key());
            assertEquals(CONTENT, script.getScript().content(),
                    "旧 registry 返回 key 时应立即回填正文，避免设计器拿到 key-only ref");

            FlowScriptRefs.save(script);

            assertEquals(CONTENT, script.getScript().content());
        } finally {
            ScriptRegistryContext.getInstance().setRegistry(original);
        }
    }

    @Test
    void should_accept_new_registry_returning_content() {
        IScriptRegistry original = ScriptRegistryContext.getInstance().getRegistry();
        try {
            ScriptRegistryContext.getInstance().setRegistry(new DefaultScriptRegistry() {
                @Override
                public String getConditionScript() {
                    return CONTENT;
                }
            });

            ConditionScript script = ConditionScript.defaultScript();

            assertNull(script.getScript().key());
            assertEquals(CONTENT, script.getScript().content());
        } finally {
            ScriptRegistryContext.getInstance().setRegistry(original);
        }
    }
}
