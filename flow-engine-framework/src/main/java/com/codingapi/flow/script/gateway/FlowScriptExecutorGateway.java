package com.codingapi.flow.script.gateway;

import java.util.Map;

/**
 * 脚本执行端口：框架只描述「执行什么」，具体引擎由 infra-script 提供。
 */
public interface FlowScriptExecutorGateway {

    /**
     * 执行脚本。
     *
     * @param metaType 脚本类型
     * @param content  脚本正文
     * @param binds    绑定对象
     * @param args     主函数参数
     * @param <T>      返回类型
     * @return 脚本返回值
     */
    <T> T invoke(String metaType, String content, Map<String, Object> binds, Object... args);
}
