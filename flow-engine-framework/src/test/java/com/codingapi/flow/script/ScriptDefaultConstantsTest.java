package com.codingapi.flow.script;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 默认脚本前后端一致性（issue #333 / #337）。
 * <p>
 * 期望值与 flow-frontend 的 {@code default-script.ts} 逐字节一致；
 * 修改任一侧默认脚本时必须同步修改另一侧与本测试。
 */
class ScriptDefaultConstantsTest {

    /**
     * 测试目标：发起人范围默认脚本必须是「任意用户」语义，不能串用 operator-load。
     */
    @Test
    void shouldUseAnyUserOperatorCreateScript() {
        assertEquals(script(
                "// @SCRIPT_TITLE 任意用户",
                "// @SCRIPT_META {\"type\":\"any\"}",
                "def run(request){",
                "    return true",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_OPERATOR_MATCH);
    }

    @Test
    void shouldKeepOperatorLoadScript() {
        assertEquals(script(
                "// @SCRIPT_TITLE 流程创建者",
                "// @SCRIPT_META {\"type\":\"creator\"}",
                "def run(request){",
                "    return [request.getCreatedOperatorKey()]",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_OPERATOR_LOAD);
    }

    @Test
    void shouldKeepNodeTitleScript() {
        assertEquals(script(
                "// @SCRIPT_TITLE 你有一条待办",
                "def run(request){",
                "    return '你有一条待办'",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_NODE_TITLE);
    }

    @Test
    void shouldKeepErrorTriggerScript() {
        assertEquals(script(
                "// @SCRIPT_TITLE 异常提示",
                "// @SCRIPT_META {\"type\":\"prompt\"}",
                "def run(request){",
                "    return [type:'prompt', message:'流程未匹配到审批人，无法继续处理，请联系流程管理员']",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_ERROR_TRIGGER);
    }

    @Test
    void shouldKeepTriggerScript() {
        assertEquals(script(
                "// @SCRIPT_TITLE 示例触发节点（打印触发日志）",
                "def run(request){",
                "    print('hello trigger node.\\n');",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_TRIGGER);
    }

    @Test
    void shouldKeepRouterAndSubProcessScripts() {
        assertEquals(script(
                "// @SCRIPT_TITLE 发起节点",
                "// @SCRIPT_META {\"node\":\"START\"}",
                "def run(request){",
                "    return request.getStartNode().getId();",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_ROUTER);
        assertEquals(script(
                "// @SCRIPT_TITLE 创建当前流程",
                "def run(request){",
                "    return request.toCreateRequest()",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_SUB_PROCESS);
        assertEquals(script(
                "// @SCRIPT_TITLE 全部子流程结束后继续",
                "def run(request){",
                "    return request.findSubProcessRecords(request.getCurrentNode().getId()).size()",
                "        == request.getSubProcessTotal();",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_SUB_PROCESS_RESULT);
    }

    @Test
    void shouldKeepCustomActionScript() {
        assertEquals(script(
                "// @SCRIPT_TITLE 默认条件 触发通过",
                "// @SCRIPT_META {\"trigger\":\"PASS\"}",
                "def run(request){",
                "    return 'PASS';",
                "}"), ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_CUSTOM);
    }

    @Test
    void shouldNotContainTrailingWhitespace() {
        ScriptDefaultConstants.class.getDeclaredFields();
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_OPERATOR_MATCH);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_OPERATOR_LOAD);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_NODE_TITLE);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_ERROR_TRIGGER);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_TRIGGER);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_ROUTER);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_SUB_PROCESS);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_SUB_PROCESS_RESULT);
        assertNoTrailingWhitespace(ScriptDefaultConstants.SCRIPT_DEFAULT_ACTION_CUSTOM);
    }

    private void assertNoTrailingWhitespace(String content) {
        for (String line : content.split("\n", -1)) {
            assertTrue(line.equals(line.stripTrailing()), "默认脚本不能包含行尾空白: [" + line + "]");
        }
    }

    private String script(String... lines) {
        return String.join("\n", lines) + "\n";
    }
}