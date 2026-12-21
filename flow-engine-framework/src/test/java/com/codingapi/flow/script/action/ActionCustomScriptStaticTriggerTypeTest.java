package com.codingapi.flow.script.action;

import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.action.actions.service.ActionConfirmation;
import com.codingapi.flow.script.ref.FlowScriptRef;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ActionCustomScript#resolveStaticTriggerType()} 静态解析与 {@link CustomAction} 委派判定。
 */
class ActionCustomScriptStaticTriggerTypeTest {

    private String resolve(String script) {
        return new ActionCustomScript(FlowScriptRef.of(script)).resolveStaticTriggerType();
    }

    @Test
    void should_return_null_for_null_or_blank_script() {
        assertNull(new ActionCustomScript((FlowScriptRef) null).resolveStaticTriggerType());
        assertNull(resolve(null));
        assertNull(resolve(""));
        assertNull(resolve("   \n\t "));
        assertNull(resolve("def run(request){}"));
        assertNull(resolve("def run(request){   }"));
    }

    @Test
    void should_resolve_single_return_string_literal_variants() {
        assertEquals("PASS", resolve("def run(request){return 'PASS'}"));
        assertEquals("PASS", resolve("def run(request){ return \"PASS\"; }"));
        assertEquals("PASS", resolve("def run() { return 'PASS' }"));
        assertEquals("PASS", resolve("def run(request, extra){ return 'PASS' }"));
        assertEquals("PASS", resolve("{return 'PASS'}"));
        assertEquals("PASS", resolve("{ return 'PASS'; }"));
        assertEquals("PASS", resolve("'PASS'"));
        assertEquals("PASS", resolve("  'PASS' ;  "));
        assertEquals("PASS", resolve("\"PASS\""));
        assertEquals("PASS", resolve("def run(request){ 'PASS' }"));
        assertEquals("SAVE", resolve("def run(request){ 'SAVE'; }"));
        assertEquals("custom_1", resolve("def run(request){ return 'custom_1' }"));
    }

    @Test
    void should_ignore_comments_while_parsing() {
        assertEquals("PASS", resolve("""
                def run(request){
                    // return 'SAVE'
                    /* if (true) { return 'SAVE' } */
                    return 'PASS' // trailing comment
                }
                """));
        assertEquals("PASS", resolve("""
                // leading comment with return 'SAVE'
                def run(request){ return 'PASS' }
                """));
        assertEquals("PASS", resolve("/* block\ncomment\n*/ def run(request){ return 'PASS' }"));
        assertEquals("PASS", resolve("def run(request){ return 'PASS' /* unterminated? no, closed */ }"));
    }

    @Test
    void should_handle_braces_and_quotes_inside_strings() {
        assertEquals("PASS", resolve("def run(request){ def s = '}'; return 'PASS' }"));
        assertEquals("PASS", resolve("def run(request){ def s = \"{\"; return 'PASS' }"));
        assertEquals("PASS", resolve("def run(request){ def s = \"a\\\"}\"; return 'PASS' }"));
        assertEquals("PASS", resolve("def run(request){ def s = 'a\\'}\\''; return 'PASS' }"));
        // 字符串中的 if/return/问号不应被识别为控制流或额外的 return
        assertEquals("PASS", resolve("def run(request){ def s = 'if else ? return return'; return 'PASS' }"));
        assertEquals("PASS", resolve("def run(request){ def s = \"if (x) { return 'SAVE' }\"; return 'PASS' }"));
    }

    @Test
    void should_reject_control_flow_and_ternary() {
        String[] controlFlow = {
                "if (true) { return 'PASS' }",
                "else { return 'PASS' }",
                "switch (x) { case 1: return 'PASS' }",
                "for (x in list) { return 'PASS' }",
                "while (true) { return 'PASS' }",
                "do { return 'PASS' } while (false)",
                "try { return 'PASS' } catch (e) { return 'SAVE' }",
                "finally { return 'PASS' }",
                "throw new RuntimeException()",
                "assert true; return 'PASS'",
                "return x ? 'PASS' : 'SAVE'"
        };
        for (String body : controlFlow) {
            assertNull(resolve("def run(request){ " + body + " }"), body);
        }
    }

    @Test
    void should_reject_multiple_or_dynamic_returns_and_non_literal_expressions() {
        assertNull(resolve("def run(request){ return 'PASS'; return 'SAVE' }"));
        assertNull(resolve("def run(request){ def f = { return 'SAVE' }; return 'PASS' }"));
        assertNull(resolve("def run(request){ return request.getFormData().get('action') }"));
        assertNull(resolve("def run(request){ return 'PASS' + 'SAVE' }"));
        assertNull(resolve("def run(request){ return 'PA SS' }"));
        assertNull(resolve("def run(request){ return PASS }"));
        assertNull(resolve("def run(request){ return }"));
        assertNull(resolve("def run(request){ return x }"));
        // return 出现在标识符中不算 return 关键字
        assertNull(resolve("def run(request){ myreturn 'PASS' }"));
        assertNull(resolve("def run(request){ returnValue('PASS') }"));
        // 非字面量裸表达式
        assertNull(resolve("PASS"));
        assertNull(resolve("def run(request){ someCall() }"));
        // 未闭合的 run 方法体
        assertNull(resolve("def run(request){ return 'PASS'"));
        assertNull(resolve("def run(request){ def s = 'unterminated }"));
    }

    @Test
    void should_expose_get_trigger_type_for_legacy_parse() {
        ActionCustomScript script = new ActionCustomScript(FlowScriptRef.of("def run(request){return \"PASS\"}"));
        assertEquals("PASS", script.getTriggerType());
        assertNull(new ActionCustomScript((FlowScriptRef) null).getTriggerType());
        assertNull(new ActionCustomScript(FlowScriptRef.of("")).getTriggerType());
    }

    @Test
    void should_resolve_custom_action_delegation() throws Exception {
        CustomAction action = CustomAction.defaultAction();

        action.setScriptRef(FlowScriptRef.of("def run(request){return 'PASS'}"));
        assertEquals("PASS", action.resolveStaticTriggerType());

        action.setScriptRef(FlowScriptRef.of("def run(request){ if (x) { return 'PASS' } }"));
        assertNull(action.resolveStaticTriggerType());

        action.setScriptRef(null);
        assertNull(action.resolveStaticTriggerType());

        // triggerFrontEvent 优先：存在前端事件时不可静态判定
        CustomAction frontEventAction = CustomAction.defaultAction();
        frontEventAction.setScriptRef(FlowScriptRef.of("def run(request){return 'PASS'}"));
        Field field = CustomAction.class.getDeclaredField("triggerFrontEvent");
        field.setAccessible(true);
        field.set(frontEventAction, "pass");
        assertNull(frontEventAction.resolveStaticTriggerType());
        field.set(frontEventAction, "  ");
        assertEquals("PASS", frontEventAction.resolveStaticTriggerType());
    }

    @Test
    void should_build_action_confirmation_variants() {
        ActionConfirmation manual = ActionConfirmation.manualNodeSelect(null);
        assertTrue(manual.isManualNodeSelectRequired());
        assertFalse(manual.hasOperatorSelectOptions());
        assertTrue(manual.requiresConfirmation());
        assertTrue(manual.getManualNodeOptions().isEmpty());
        assertTrue(manual.getOperatorSelectOptions().isEmpty());

        ActionConfirmation operator = ActionConfirmation.operatorSelect(null);
        assertFalse(operator.isManualNodeSelectRequired());
        assertFalse(operator.hasOperatorSelectOptions());
        assertFalse(operator.requiresConfirmation());
        assertNull(operator.getManualNodeOptions());
        assertTrue(operator.getOperatorSelectOptions().isEmpty());
    }
}
