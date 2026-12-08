package com.codingapi.flow.script.node;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.error.ErrorThrow;
import com.codingapi.flow.script.operator.OperatorScriptResultResolver;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Map;


/**
 * 异常触发脚本
 * <p>
 * 返回值支持四种写法（issue #296）：
 * <ul>
 *     <li>{@code Map}：{@code [type:'prompt', message:'...']} 异常提示，或 {@code [type:'node', node:'节点id']} /
 *     {@code [type:'operators', operators:[1,2]]} 显式声明类型；</li>
 *     <li>{@code String}：跳转节点 id（历史写法）；</li>
 *     <li>{@code List}：默认审批人员列表（历史写法）；</li>
 *     <li>{@code Number}：单个默认审批人员 id（历史写法）。</li>
 * </ul>
 * 人员列表经 {@link OperatorScriptResultResolver} 解析，支持 {@code List<Long>} /
 * {@code List<OperatorKey>} / {@code List<IFlowOperator>} 三种元素形态（issue #303）。
 * 历史写法全部保持兼容。
 */
@AllArgsConstructor
public class ErrorTriggerScript {

    /**
     * 脚本类型标识，用于解析异常上下文
     */
    private static final String SCRIPT_TYPE = "errorTrigger";

    @Getter
    @GroovyScript(type = FlowScriptTypes.ERROR_TRIGGER, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public ErrorTriggerScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.ERROR_TRIGGER, script, "ErrorTriggerScript#script"));
    }

    public ErrorThrow execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        Object value = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.ERROR_TRIGGER, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
        if (value instanceof Map<?, ?> map) {
            return parseMap(session, map);
        }
        if (value instanceof String nodeId) {
            ErrorThrow errorThrow = new ErrorThrow();
            errorThrow.setNode(session.getNode(nodeId));
            return errorThrow;
        }
        if (value instanceof List<?> operators) {
            return parseOperators(session, operators);
        }

        ErrorThrow errorThrow = new ErrorThrow();
        errorThrow.setOperators(
                new OperatorScriptResultResolver(session.getRepositoryHolder(), SCRIPT_TYPE).resolve(value));
        return errorThrow;

    }

    /**
     * 解析 Map 形式的返回值
     *
     * @param session 当前会话
     * @param map     脚本返回值
     * @return 异常处理配置
     */
    private ErrorThrow parseMap(FlowSession session, Map<?, ?> map) {
        String type = map.get("type") == null ? null : String.valueOf(map.get("type"));
        if (ErrorThrow.Type.PROMPT.name().equalsIgnoreCase(type) || "prompt".equalsIgnoreCase(type)) {
            Object message = map.get("message");
            return ErrorThrow.prompt(message == null ? null : String.valueOf(message));
        }
        if (ErrorThrow.Type.NODE.name().equalsIgnoreCase(type)) {
            Object nodeId = map.get("node");
            ErrorThrow errorThrow = new ErrorThrow();
            errorThrow.setNode(nodeId == null ? null : session.getNode(String.valueOf(nodeId)));
            return errorThrow;
        }
        if (ErrorThrow.Type.OPERATORS.name().equalsIgnoreCase(type)) {
            Object operators = map.get("operators");
            if (operators instanceof List<?> userIds) {
                return parseOperators(session, userIds);
            }
            return new ErrorThrow();
        }
        // 未声明 type 时按字段存在性推断：message 优先（提示），其次 node，最后 operators
        if (map.get("message") != null) {
            return ErrorThrow.prompt(String.valueOf(map.get("message")));
        }
        if (map.get("node") != null) {
            ErrorThrow errorThrow = new ErrorThrow();
            errorThrow.setNode(session.getNode(String.valueOf(map.get("node"))));
            return errorThrow;
        }
        if (map.get("operators") instanceof List<?> userIds) {
            return parseOperators(session, userIds);
        }
        return new ErrorThrow();
    }

    private ErrorThrow parseOperators(FlowSession session, List<?> operators) {
        ErrorThrow errorThrow = new ErrorThrow();
        errorThrow.setOperators(
                new OperatorScriptResultResolver(session.getRepositoryHolder(), SCRIPT_TYPE).resolve(operators));
        return errorThrow;
    }

    /**
     * 默认节点脚本
     */
    public static ErrorTriggerScript defaultScript() {
        return new ErrorTriggerScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.ERROR_TRIGGER, ScriptRegistryContext.getInstance().getErrorTriggerScript(), "ErrorTriggerScript#default"));
    }

}
