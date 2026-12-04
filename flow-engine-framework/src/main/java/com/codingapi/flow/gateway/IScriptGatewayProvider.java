package com.codingapi.flow.gateway;

/**
 * 脚本 Gateway 装配入口。由 JDK ServiceLoader 发现，或由 starter 显式注册覆盖。
 */
public interface IScriptGatewayProvider {

    IScriptExecutor executor();

    IScriptResolver resolver();

    IScriptEditor editor();
}
