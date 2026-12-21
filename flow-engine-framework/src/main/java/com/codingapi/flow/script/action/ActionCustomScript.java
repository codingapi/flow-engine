package com.codingapi.flow.script.action;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.script.utils.GroovyScriptUtils;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 自定义脚本
 */
@AllArgsConstructor
public class ActionCustomScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.ACTION_CUSTOM, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public ActionCustomScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.ACTION_CUSTOM, script, "ActionCustomScript#script"));
    }


    /**
     * 获取触发类型
     */
    public String getTriggerType(){
        String scriptData = resolveScriptContent();
        if(!StringUtils.hasText(scriptData)){
            return null;
        }

        String returnData = GroovyScriptUtils.getReturnScript(scriptData);
        if(StringUtils.hasText(returnData)){
            return returnData.replace("\"","").replace("'","");
        }
        return null;
    }

    /**
     * 静态解析脚本返回的目标动作类型（不执行脚本）。
     *
     * <p>仅在脚本存在唯一 return 且其表达式为单个字符串字面量时返回该字面量；
     * 动态表达式、多个 return、存在分支/异常控制流、前端事件或空脚本均返回 {@code null}，
     * 表示无法静态判定，调用方必须向使用者返回明确信号而不是当作空需求。
     *
     * @return 可静态确定的动作类型；无法静态判定时返回 {@code null}
     */
    public String resolveStaticTriggerType() {
        String scriptData = resolveScriptContent();
        if (!StringUtils.hasText(scriptData)) {
            return null;
        }
        String content = stripComments(scriptData);
        String body = extractRunBody(content);
        if (!StringUtils.hasText(body)) {
            return null;
        }
        String withoutStrings = maskStrings(body);
        if (controlFlowPattern().matcher(withoutStrings).find()) {
            return null;
        }
        List<Integer> returnPositions = returnPositions(body);
        if (returnPositions.isEmpty()) {
            return extractStringLiteral(body.trim());
        }
        if (returnPositions.size() > 1) {
            return null;
        }
        int returnPosition = returnPositions.get(0);
        String afterReturn = body.substring(returnPosition + "return".length()).trim();
        return extractStringLiteral(afterReturn);
    }

    private String resolveScriptContent() {
        if (script == null) {
            return null;
        }
        String scriptData = script.content();
        if (!StringUtils.hasText(scriptData) && script.key() != null) {
            scriptData = FlowScriptJsonContext.getInstance()
                    .resolveContent(script.key(), "ActionCustomScript#script");
        }
        return StringUtils.hasText(scriptData) ? scriptData : null;
    }

    private Pattern controlFlowPattern() {
        return Pattern.compile("\\b(if|else|switch|case|for|while|do|try|catch|finally|throw|assert)\\b|\\?");
    }

    private Pattern stringLiteralPattern() {
        return Pattern.compile("^(['\"])([A-Za-z0-9_]+)\\1\\s*;?$");
    }

    private String extractRunBody(String content) {
        Matcher matcher = Pattern.compile("def\\s+run\\s*\\([^)]*\\)\\s*\\{").matcher(content);
        if (!matcher.find()) {
            String trimmed = content.trim();
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                return trimmed.substring(1, trimmed.length() - 1);
            }
            return trimmed;
        }
        int start = matcher.end();
        int depth = 1;
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        for (int i = start; i < content.length(); i++) {
            char c = content.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if ((inSingle || inDouble) && c == '\\') {
                escaped = true;
                continue;
            }
            if (!inDouble && c == '\'') {
                inSingle = !inSingle;
                continue;
            }
            if (!inSingle && c == '"') {
                inDouble = !inDouble;
                continue;
            }
            if (inSingle || inDouble) {
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return content.substring(start, i);
                }
            }
        }
        return null;
    }

    private String stripComments(String source) {
        StringBuilder result = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (escaped) {
                result.append(c);
                escaped = false;
                continue;
            }
            if ((inSingle || inDouble) && c == '\\') {
                result.append(c);
                escaped = true;
                continue;
            }
            if (!inDouble && c == '\'') {
                inSingle = !inSingle;
                result.append(c);
                continue;
            }
            if (!inSingle && c == '"') {
                inDouble = !inDouble;
                result.append(c);
                continue;
            }
            if (!inSingle && !inDouble) {
                if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                    while (i < source.length() && source.charAt(i) != '\n') {
                        i++;
                    }
                    if (i < source.length()) {
                        result.append('\n');
                    }
                    continue;
                }
                if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                    i += 2;
                    while (i + 1 < source.length()
                            && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                        if (source.charAt(i) == '\n') {
                            result.append('\n');
                        }
                        i++;
                    }
                    i++;
                    continue;
                }
            }
            result.append(c);
        }
        return result.toString();
    }

    private String maskStrings(String source) {
        StringBuilder result = new StringBuilder(source.length());
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (escaped) {
                result.append(inSingle || inDouble ? ' ' : c);
                escaped = false;
                continue;
            }
            if ((inSingle || inDouble) && c == '\\') {
                result.append(' ');
                escaped = true;
                continue;
            }
            if (!inDouble && c == '\'') {
                inSingle = !inSingle;
                result.append(inSingle || inDouble ? ' ' : c);
                continue;
            }
            if (!inSingle && c == '"') {
                inDouble = !inDouble;
                result.append(inSingle || inDouble ? ' ' : c);
                continue;
            }
            result.append(inSingle || inDouble ? ' ' : c);
        }
        return result.toString();
    }

    private List<Integer> returnPositions(String body) {
        List<Integer> positions = new ArrayList<>();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if ((inSingle || inDouble) && c == '\\') {
                escaped = true;
                continue;
            }
            if (!inDouble && c == '\'') {
                inSingle = !inSingle;
                continue;
            }
            if (!inSingle && c == '"') {
                inDouble = !inDouble;
                continue;
            }
            if (inSingle || inDouble) {
                continue;
            }
            if (body.startsWith("return", i)
                    && isBoundary(body, i - 1)
                    && isBoundary(body, i + "return".length())) {
                positions.add(i);
            }
        }
        return positions;
    }

    private boolean isBoundary(String text, int index) {
        if (index < 0 || index >= text.length()) {
            return true;
        }
        char c = text.charAt(index);
        return !Character.isLetterOrDigit(c) && c != '_';
    }

    private String extractStringLiteral(String expression) {
        if (!StringUtils.hasText(expression)) {
            return null;
        }
        Matcher matcher = stringLiteralPattern().matcher(expression);
        if (!matcher.matches()) {
            return null;
        }
        return matcher.group(2);
    }

    /**
     * 返回的动作类型的type
     */
    public String execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        return FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ACTION_CUSTOM, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    /**
     * 默认节点脚本
     */
    public static ActionCustomScript defaultScript() {
        return new ActionCustomScript(FlowScriptJsonContext.getInstance().fromJson(FlowScriptTypes.ACTION_CUSTOM, ScriptRegistryContext.getInstance().getActionCustomScript(), "ActionCustomScript#default"));
    }

}
