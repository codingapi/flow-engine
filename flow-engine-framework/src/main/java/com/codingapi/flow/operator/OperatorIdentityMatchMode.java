package com.codingapi.flow.operator;

/**
 * 身份参与「办理权限」判定的模式（issue #297）。
 *
 * <p>身份的本质作用是给流程脚本提供上下文（例如 a 身份对应的领导是 L1、b 身份对应 L2），
 * 并在流程记录上留痕。它不应该成为「同一个人能否办理自己待办」的拦路石，因此把
 * 「身份是否参与权限判定」抽成可配置项：
 * <ul>
 *     <li>{@link #STRICT}：{@code userId + identity} 必须同时一致才允许办理（issue #288 的语义，框架默认）；</li>
 *     <li>{@link #USER_ONLY}：只校验 {@code userId}，身份仅用于脚本执行与留痕（推荐业务默认）。</li>
 * </ul>
 *
 * <p>模式由 starter 通过 {@code codingapi.flow.identity.match-mode} 配置，并在启动时写入
 * {@link OperatorIdentityPolicy}，框架内部所有涉及「能否办理」的判断统一读取该策略。
 *
 * @see OperatorIdentityPolicy
 */
public enum OperatorIdentityMatchMode {

    /**
     * 严格模式：人员与身份都必须匹配。
     */
    STRICT,

    /**
     * 仅人员模式：只要求是同一个人，不限制其当前身份。
     */
    USER_ONLY;

    /**
     * 宽松解析配置值，兼容 {@code USER_ONLY}、{@code user-only}、{@code user_only} 等写法。
     *
     * @param value 配置值
     * @return 匹配模式，无法识别时返回 {@code null}
     */
    public static OperatorIdentityMatchMode parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().replace('-', '_').toUpperCase();
        for (OperatorIdentityMatchMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return null;
    }
}
