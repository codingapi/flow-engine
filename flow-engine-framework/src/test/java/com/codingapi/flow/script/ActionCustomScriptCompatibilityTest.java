package com.codingapi.flow.script;

import com.codingapi.flow.script.action.ActionCustomScript;
import com.codingapi.flow.script.factory.FlowGroovyScriptFactory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 兼容 setScript(key) 这类只带 key 的引用：静态解析触发类型时也要能回填正文。
 */
class ActionCustomScriptCompatibilityTest {

    @Test
    void should_resolve_content_when_parsing_trigger_type_from_key_only_ref() {
        TestScriptSupport.ensure();
        String content = "// @SCRIPT_TITLE 触发\ndef run(request){ return 'PASS' }";
        String key = FlowGroovyScriptFactory.createActionCustomScript(content).getKey();

        ActionCustomScript script = new ActionCustomScript(key);

        assertEquals("PASS", script.getTriggerType());
    }
}
