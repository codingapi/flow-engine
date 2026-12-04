package com.codingapi.flow.gateway;

import java.util.Map;

/**
 * 脚本执行端口。framework 只认识不透明的脚本引用，解释与执行由 infrastructure 实现。
 */
public interface IScriptExecutor {

    /**
     * 按脚本引用执行。
     *
     * @param ref   流程定义中的脚本引用（key、正文或其他实现自定义形态）
     * @param binds 绑定变量（如 {@code $bind}），不作为脚本方法的位置参数
     * @param args  脚本方法的位置参数
     */
    <T> T execute(String ref, Map<String, Object> binds, Object... args);

    /**
     * 按运行时固化的脚本正文执行，不读取设计态脚本对象。
     */
    <T> T executeContent(String ref, String content, Map<String, Object> binds, Object... args);

    /**
     * 读取脚本正文，供不执行脚本的静态解析使用。
     */
    String getScript(String ref);
}
