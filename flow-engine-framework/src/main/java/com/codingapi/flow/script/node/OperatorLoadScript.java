package com.codingapi.flow.script.node;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.operator.IFlowOperator;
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
 * 人员加载脚本
 *
 * <p>返回值经 {@link OperatorScriptResultResolver} 解析，支持 {@code List<Long>} /
 * {@code List<OperatorKey>} / {@code List<IFlowOperator>}（issue #303）。
 */
@AllArgsConstructor
public class OperatorLoadScript {

    /**
     * 脚本类型标识，用于解析异常上下文
     */
    private static final String SCRIPT_TYPE = "operatorLoad";


    @Getter
    @GroovyScript(type = FlowScriptTypes.OPERATOR_LOAD, mode = ScriptMode.REF)
    private FlowScriptRef script;

    /**
     * Legacy constructor: accepts a script key or historical inline content.
     *
     * @param script script key or inline content
     */
    public OperatorLoadScript(String script) {
        this(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.OPERATOR_LOAD, script, "OperatorLoadScript#script"));
    }

    public List<IFlowOperator> execute(FlowSession session) {
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        Object scriptResult = FlowScriptRuntimeContext.getInstance()
                .invoke(FlowScriptTypes.OPERATOR_LOAD, script, Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
        return new OperatorScriptResultResolver(session.getRepositoryHolder(), SCRIPT_TYPE).resolve(scriptResult);
    }

    /**
     * 流程创建者
     */
    public static OperatorLoadScript defaultScript() {
        return new OperatorLoadScript(FlowScriptJsonContext.getInstance().fromLegacyString(FlowScriptTypes.OPERATOR_LOAD, ScriptRegistryContext.getInstance().getOperatorLoadScript(), "OperatorLoadScript#default"));
    }

}
