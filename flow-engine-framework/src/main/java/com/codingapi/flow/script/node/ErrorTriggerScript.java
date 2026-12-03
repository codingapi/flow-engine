package com.codingapi.flow.script.node;

import com.codingapi.flow.error.ErrorThrow;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.springboot.script.annotation.GroovyScript;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.ArrayList;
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
 *     <li>{@code List}：默认审批人员 id 列表（历史写法）；</li>
 *     <li>{@code Number}：单个默认审批人员 id（历史写法）。</li>
 * </ul>
 * 历史写法全部保持兼容。
 */
@AllArgsConstructor
public class ErrorTriggerScript {

    @Getter
    @GroovyScript
    private final String script;

    public ErrorThrow execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        Object value = FlowScriptRuntimeContext.getInstance()
                .getGroovyScript(script)
                .invoke(Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
        if (value instanceof Map<?, ?> map) {
            return parseMap(session, map);
        }
        if (value instanceof String nodeId) {
            ErrorThrow errorThrow = new ErrorThrow();
            errorThrow.setNode(session.getNode(nodeId));
            return errorThrow;
        }
        if (value instanceof List<?> userIds) {
            return parseOperators(session, userIds);
        }

        long userId = Long.parseLong(String.valueOf(value));
        ErrorThrow errorThrow = new ErrorThrow();
        List<IFlowOperator> operatorList = new ArrayList<>();
        operatorList.add(session.getRepositoryHolder().getOperatorById(userId));
        errorThrow.setOperators(operatorList);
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

    private ErrorThrow parseOperators(FlowSession session, List<?> userIds) {
        List<Long> operatorIds = new ArrayList<>();
        for (Object userId : userIds) {
            operatorIds.add(Long.parseLong(String.valueOf(userId)));
        }
        ErrorThrow errorThrow = new ErrorThrow();
        errorThrow.setOperators(session.getRepositoryHolder().findOperatorByIds(operatorIds));
        return errorThrow;
    }

    /**
     * 默认节点脚本
     */
    public static ErrorTriggerScript defaultScript() {
        return new ErrorTriggerScript(ScriptRegistryContext.getInstance().getErrorTriggerScript());
    }

}
