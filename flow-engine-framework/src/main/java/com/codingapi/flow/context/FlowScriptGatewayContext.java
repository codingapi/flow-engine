package com.codingapi.flow.context;

import com.codingapi.flow.gateway.FlowScriptExecutorGateway;
import com.codingapi.flow.gateway.FlowScriptRepositoryGateway;

/**
 * 脚本 Gateway 注册上下文。
 * <p>
 * 与 {@code RepositoryHolderContext} 保持一致：框架内是静态上下文，由 starter/infra-script
 * 在启动阶段注册实现；未注册时 fail-fast，避免静默使用空实现。
 */
public final class FlowScriptGatewayContext {

    private static final FlowScriptGatewayContext INSTANCE = new FlowScriptGatewayContext();

    private volatile FlowScriptExecutorGateway executorGateway;

    private volatile FlowScriptRepositoryGateway repositoryGateway;

    private FlowScriptGatewayContext() {
    }

    public static FlowScriptGatewayContext getInstance() {
        return INSTANCE;
    }

    /**
     * 注册执行与存储端口。
     *
     * @param executorGateway   执行端口
     * @param repositoryGateway 存储端口
     */
    public void register(FlowScriptExecutorGateway executorGateway,
                         FlowScriptRepositoryGateway repositoryGateway) {
        if (executorGateway == null || repositoryGateway == null) {
            throw new IllegalArgumentException("Flow script gateways cannot be null");
        }
        this.executorGateway = executorGateway;
        this.repositoryGateway = repositoryGateway;
    }

    public FlowScriptExecutorGateway executor() {
        FlowScriptExecutorGateway gateway = this.executorGateway;
        if (gateway == null) {
            throw new IllegalStateException("FlowScriptExecutorGateway is not registered. "
                    + "Add flow-engine-starter-infra-script or register a test gateway");
        }
        return gateway;
    }

    public FlowScriptRepositoryGateway repository() {
        FlowScriptRepositoryGateway gateway = this.repositoryGateway;
        if (gateway == null) {
            throw new IllegalStateException("FlowScriptRepositoryGateway is not registered. "
                    + "Add flow-engine-starter-infra-script or register a test gateway");
        }
        return gateway;
    }

    /**
     * 是否已注册（仅用于启动检查/测试）。
     */
    public boolean isRegistered() {
        return this.executorGateway != null && this.repositoryGateway != null;
    }

    /**
     * 清空注册（仅测试使用）。
     */
    public void clear() {
        this.executorGateway = null;
        this.repositoryGateway = null;
    }
}
