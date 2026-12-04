package com.codingapi.flow.gateway;

import java.util.ServiceLoader;

/**
 * 脚本 Gateway 上下文。framework 唯一访问脚本能力的入口，主源码不依赖任何脚本引擎。
 */
public class FlowScriptGatewayContext {

    private static final FlowScriptGatewayContext INSTANCE = new FlowScriptGatewayContext();

    public static FlowScriptGatewayContext getInstance() {
        return INSTANCE;
    }

    private volatile IScriptExecutor executor;
    private volatile IScriptResolver resolver;
    private volatile IScriptEditor editor;
    private volatile boolean discovered;

    /** 显式装配，优先级高于 ServiceLoader 发现。 */
    public void register(IScriptGatewayProvider provider) {
        this.executor = provider.executor();
        this.resolver = provider.resolver();
        this.editor = provider.editor();
        this.discovered = true;
    }

    public IScriptExecutor executor() {
        ensureDiscovered();
        return require(executor, "IScriptExecutor");
    }

    public IScriptResolver resolver() {
        ensureDiscovered();
        return require(resolver, "IScriptResolver");
    }

    public IScriptEditor editor() {
        ensureDiscovered();
        return require(editor, "IScriptEditor");
    }

    /** 仅供测试清理，恢复到未装配状态。 */
    public void clear() {
        this.executor = null;
        this.resolver = null;
        this.editor = null;
        this.discovered = false;
    }

    private synchronized void ensureDiscovered() {
        if (discovered) {
            return;
        }
        discovered = true;
        if (executor != null && resolver != null && editor != null) {
            return;
        }
        for (IScriptGatewayProvider provider : ServiceLoader.load(IScriptGatewayProvider.class)) {
            if (executor == null) {
                executor = provider.executor();
            }
            if (resolver == null) {
                resolver = provider.resolver();
            }
            if (editor == null) {
                editor = provider.editor();
            }
            break;
        }
    }

    private <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalStateException("脚本 Gateway 未注册：" + name
                    + "，请引入 flow-engine-starter 或注册 IScriptGatewayProvider");
        }
        return value;
    }
}
