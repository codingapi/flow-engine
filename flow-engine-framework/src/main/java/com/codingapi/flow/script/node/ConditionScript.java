package com.codingapi.flow.script.node;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.registry.ScriptRegistryContext;
import com.codingapi.flow.script.ref.FlowScriptRefContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.runtime.FlowScriptContext;
import com.codingapi.flow.script.runtime.FlowScriptRuntimeContext;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.annotation.ScriptMode;
import com.codingapi.script.domain.ScriptKeyRef;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/**
 * 条件脚本。
 * <p>
 * 字段是脚本引用而不是裸字符串：流程定义的 JSON 里只写 key，正文留在脚本仓储（见
 * {@link FlowScriptRefContext}）。执行时按 key 取正文，运行态优先使用当前流程版本的脚本快照。
 */
@AllArgsConstructor
public class ConditionScript {

    @Getter
    @GroovyScript(type = FlowScriptTypes.CONDITION, mode = ScriptMode.REF)
    private final ScriptKeyRef script;

    /**
     * 兼容既有构造方式：入参是脚本 key（存量定义与构建器都按 key 传递）。
     *
     * @param scriptKey 脚本 key，空值表示未配置脚本
     */
    public ConditionScript(String scriptKey) {
        this(FlowScriptRefContext.getInstance().fromJson(FlowScriptTypes.CONDITION, scriptKey));
    }

    public boolean execute(FlowSession session) {
        String key = this.script == null ? null : this.script.key();
        if (key == null || key.isBlank()) {
            throw FlowStateException.scriptNotPersisted("ConditionScript#script");
        }
        GroovyScriptRequest request = new GroovyScriptRequest(session);
        return FlowScriptRuntimeContext.getInstance()
                .getGroovyScript(key)
                .invoke(Map.of("$bind", new GroovyScriptBind(FlowScriptContext.getInstance())), request);
    }

    public static ConditionScript defaultScript() {
        return new ConditionScript(ScriptRegistryContext.getInstance().getConditionScript());
    }
}
