package com.codingapi.flow.script.runtime;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.gateway.IScriptExecutor;

import java.util.Map;

/**
 * 流程运行时脚本入口。
 * <p>
 * framework 不认识脚本引擎：脚本引用的解释、正文读取与执行全部委托 {@link IScriptExecutor}。
 * 运行时快照的判定留在此处（业务语义）——运行态优先执行流程发起时固化的正文，
 * 避免设计期修改脚本污染在途流程。
 */
public class FlowScriptRuntimeContext {

    private final static FlowScriptRuntimeContext instance = new FlowScriptRuntimeContext();

    public static FlowScriptRuntimeContext getInstance() {
        return instance;
    }

    /**
     * 执行脚本引用。
     *
     * @param ref   流程定义中的脚本引用
     * @param binds 绑定变量（如 {@code $bind}），不作为位置参数
     * @param args  脚本方法的位置参数
     */
    public <T> T execute(String ref, Map<String, Object> binds, Object... args) {
        String snapshot = FlowRuntimeScriptLocalCache.getInstance().get(ref);
        IScriptExecutor executor = FlowScriptGatewayContext.getInstance().executor();
        return snapshot != null
                ? executor.executeContent(ref, snapshot, binds, args)
                : executor.execute(ref, binds, args);
    }

    /**
     * 读取脚本正文。运行态优先返回快照正文；引用未注册时由端口给出明确异常。
     */
    public String getScript(String ref) {
        String snapshot = FlowRuntimeScriptLocalCache.getInstance().get(ref);
        if (snapshot != null) {
            return snapshot;
        }
        return FlowScriptGatewayContext.getInstance().executor().getScript(ref);
    }
}
