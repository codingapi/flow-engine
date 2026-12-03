package com.codingapi.flow.operator;

/**
 * 身份参与「参与人判定」的模式（issue #297）。
 *
 * <p>身份的本质作用是给流程脚本提供上下文（例如 a 身份对应的领导是 L1、b 身份对应 L2），
 * 并在流程记录上留痕。它不应该成为「同一个人能否办理自己待办」的拦路石，因此把
 * 「身份是否参与参与人判定」抽成可配置项。
 *
 * <p>本枚举是<b>策略</b>：判定行为由各常量自己回答（{@link #match(OperatorKey, OperatorKey)}、
 * {@link #identityDistinguishes()}），调用方不得用 {@code if (mode == ...)} 再分支，
 * 否则新增一种模式就要改动所有使用者。
 * <ul>
 *     <li>{@link #STRICT}：{@code userId + identity} 必须同时一致（issue #288 的语义，框架默认）；</li>
 *     <li>{@link #USER_ONLY}：只校验 {@code userId}，身份仅用于脚本执行与留痕（推荐业务默认）。</li>
 * </ul>
 *
 * <p>模式由 starter 通过 {@code codingapi.flow.identity.match-mode} 配置，并在启动时写入
 * {@link OperatorIdentityContext}，框架内部所有涉及「是否同一参与人」的判断统一读取该策略。
 *
 * @see OperatorIdentityContext
 */
public enum OperatorIdentityMatchMode {

    /**
     * 严格模式：人员与身份都必须匹配。
     */
    STRICT {
        @Override
        public boolean match(OperatorKey left, OperatorKey right) {
            return left.operatorId() == right.operatorId()
                    && left.identityEquals(right.identity());
        }

        @Override
        public boolean identityDistinguishes() {
            return true;
        }
    },

    /**
     * 仅人员模式：只要求是同一个人，不限制其当前身份。
     */
    USER_ONLY {
        @Override
        public boolean match(OperatorKey left, OperatorKey right) {
            return left.operatorId() == right.operatorId();
        }

        @Override
        public boolean identityDistinguishes() {
            return false;
        }
    };

    /**
     * 判断两个参与人标识是否为同一参与人。
     *
     * @param left  参与人标识
     * @param right 参与人标识
     * @return true 表示同一参与人
     */
    public abstract boolean match(OperatorKey left, OperatorKey right);

    /**
     * 身份是否区分参与人。
     *
     * <p>该判定决定「参与人键」与「待办合并键」是否携带身份后缀，是键模型的唯一入参，
     * 调用方不得自行按模式拼键。
     *
     * @return true 表示参与人由 {@code (人员id, 身份)} 共同标识
     */
    public abstract boolean identityDistinguishes();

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
