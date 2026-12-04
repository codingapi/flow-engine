package com.codingapi.flow.gateway;

import java.util.Map;

/**
 * 脚本执行端口（issue #316）。
 * <p>
 * framework 只通过该端口执行流程脚本；脚本引擎的选型、脚本对象的构造与编译由
 * {@code flow-engine-starter-infra-groovy} 实现，并由 starter 在启动时注册。
 * 这样换掉脚本引擎时业务模型零改动。
 * <p>
 * 用法示例：
 * <pre>{@code
 * String nodeId = FlowScriptRuntimeContext.getInstance().execute(scriptKey, binds, request);
 * }</pre>
 * <p>
 * 绑定变量（{@code $bind}）与位置参数必须分开表达：脚本引擎把它们当作两类入参处理，
 * 合并在一个变长参数里会让 {@code run(request)} 收到两个参数。
 * <p>
 * 端口未注册时，framework 回退到存量 Groovy 通道，保证无 Spring 环境下的行为不变。
 * 运行时快照的判定属于业务语义，由 {@code FlowScriptRuntimeContext} 统一完成，
 * 实现只负责「按 key 执行」与「按内容执行」两种形态。
 */
public interface IScriptExecutor {

    /**
     * 按脚本 key 执行设计态脚本。
     *
     * @param scriptKey 脚本 key
     * @param binds     绑定变量（如 {@code $bind}），不参与脚本方法的位置参数匹配
     * @param args      脚本方法的位置参数
     * @param <T>       脚本返回值类型
     * @return 脚本执行结果
     */
    <T> T execute(String scriptKey, Map<String, Object> binds, Object... args);

    /**
     * 按给定脚本正文执行运行时快照，不读取设计态脚本对象。
     *
     * @param scriptKey     脚本 key
     * @param scriptContent 运行时固化的脚本正文
     * @param binds         绑定变量
     * @param args          脚本方法的位置参数
     * @param <T>           脚本返回值类型
     * @return 脚本执行结果
     */
    <T> T executeContent(String scriptKey, String scriptContent, Map<String, Object> binds, Object... args);

    /**
     * 读取设计态脚本正文。
     *
     * @param scriptKey 脚本 key
     * @return 脚本正文
     */
    String getScript(String scriptKey);
}
