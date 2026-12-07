package com.codingapi.flow.script.ref;

/**
 * 脚本槽位的元信息类型常量。
 * <p>
 * 值与 {@code FlowGroovyScriptFactory} 中脚本的 {@code typeTwo} 保持一致，是「槽位 → 类型」的唯一真源：
 * 字段注解 {@code @GroovyScript(type = ...)} 必须引用这里的常量，禁止在各处写字面量，
 * 否则注解、工厂、批量持久化三处的类型会各自漂移。
 */
public final class FlowScriptTypes {

    public static final String ROUTER = "router-script";
    public static final String NODE_TITLE = "node-title";
    public static final String CONDITION = "condition";
    public static final String TRIGGER = "trigger";
    public static final String SUB_PROCESS = "sub-process";
    public static final String SUB_PROCESS_RESULT = "sub-process-result";
    public static final String OPERATOR_LOAD = "operator-load";
    public static final String OPERATOR_MATCH = "operator-match";
    public static final String ERROR_TRIGGER = "error-trigger";
    public static final String ACTION_DISPLAY = "action-display";
    public static final String ACTION_CUSTOM = "action-custom";
    public static final String ACTION_REJECT = "action-reject";

    private FlowScriptTypes() {
    }
}
