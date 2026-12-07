package com.codingapi.flow.script.ref;

import lombok.Getter;
import lombok.Setter;

/**
 * 脚本正文持久化端口的上下文。
 * <p>
 * 与 {@code FlowIDGeneratorGatewayContext} 同一形态：默认给出可直接工作的实现，
 * 接入新一代脚本框架时通过 {@link #setGateway(FlowScriptKeyGateway)} 替换，
 * 业务代码只依赖 {@link FlowScriptKeyGateway}。
 */
public class FlowScriptKeyGatewayContext {

    @Getter
    private final static FlowScriptKeyGatewayContext instance = new FlowScriptKeyGatewayContext();

    @Setter
    private FlowScriptKeyGateway gateway = new LegacyScriptKeyGateway();

    private FlowScriptKeyGatewayContext() {
    }

    public FlowScriptKeyGateway gateway() {
        return this.gateway;
    }
}
