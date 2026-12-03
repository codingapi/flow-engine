package com.codingapi.flow.operator;

/**
 * 身份匹配策略（issue #297）。
 *
 * <p>所有「当前用户能否办理/撤回/催办/减签某条流程记录」的判断都必须经过本类，
 * 禁止在业务代码里直接写 {@code userId == ... && identity.equals(...)}，
 * 否则会出现「能审批但不能撤回」「同人换身份被误记为干预」这类半开状态。
 *
 * <p>判定逻辑本身不在这里：由 {@link OperatorKey#matches(OperatorKey, OperatorIdentityMatchMode)}
 * 回答，本类只负责「持有当前模式 + 把模式传下去」。比较逻辑只有一份定义点。
 *
 * <p>默认 {@link OperatorIdentityMatchMode#STRICT}，由 starter 在启动时按配置覆盖
 * （{@code codingapi.flow.identity.match-mode}，starter 侧默认 {@code USER_ONLY}）。
 * 只使用 framework 的接入方不配置时保持历史行为。
 *
 * @see OperatorIdentityMatchMode
 */
public final class OperatorIdentityPolicy {

    private static volatile OperatorIdentityMatchMode matchMode = OperatorIdentityMatchMode.STRICT;

    private OperatorIdentityPolicy() {
    }

    /**
     * 当前生效的匹配模式。
     *
     * @return 匹配模式，不为 null
     */
    public static OperatorIdentityMatchMode matchMode() {
        return matchMode;
    }

    /**
     * 设置匹配模式，{@code null} 表示回到框架默认（严格模式）。
     *
     * @param mode 匹配模式
     */
    public static void setMatchMode(OperatorIdentityMatchMode mode) {
        matchMode = mode == null ? OperatorIdentityMatchMode.STRICT : mode;
    }

    /**
     * 恢复框架默认模式，主要供测试清理静态状态。
     */
    public static void reset() {
        matchMode = OperatorIdentityMatchMode.STRICT;
    }

    /**
     * 当前用户是否就是记录上的参与人（可办理该记录）。
     *
     * @param current                当前操作者
     * @param recordOperatorId       记录上的参与人 id
     * @param recordOperatorIdentity 记录上的参与人身份
     * @return true 表示允许办理
     */
    public static boolean matches(IFlowOperator current, long recordOperatorId, String recordOperatorIdentity) {
        if (current == null) {
            return false;
        }
        return matches(OperatorKey.of(current), OperatorKey.of(recordOperatorId, recordOperatorIdentity));
    }

    /**
     * 判断两个 {@code (id, identity)} 是否代表同一个参与人。
     *
     * <p>判定本身由 {@link OperatorKey#matches(OperatorKey, OperatorIdentityMatchMode)} 回答，
     * 本方法只负责把「当前生效的模式」传下去，不重复实现比较逻辑。
     *
     * @param currentOperatorId       当前操作者 id
     * @param currentOperatorIdentity 当前操作者身份
     * @param recordOperatorId        记录上的参与人 id
     * @param recordOperatorIdentity  记录上的参与人身份
     * @return true 表示匹配
     */
    public static boolean matches(long currentOperatorId,
                                  String currentOperatorIdentity,
                                  long recordOperatorId,
                                  String recordOperatorIdentity) {
        return matches(OperatorKey.of(currentOperatorId, currentOperatorIdentity),
                OperatorKey.of(recordOperatorId, recordOperatorIdentity));
    }

    /**
     * 按当前模式判定两个参与人标识是否同一参与人。
     *
     * @param left  参与人标识
     * @param right 参与人标识
     * @return true 表示同一参与人
     */
    public static boolean matches(OperatorKey left, OperatorKey right) {
        if (left == null) {
            return false;
        }
        return left.matches(right, matchMode);
    }

    /**
     * 判断两个人员对象是否代表「同一个人」在当前模式下可互相替代。
     *
     * <p>用于同人自动通过（#224/#226）等「按人合并」的场景：严格模式按人员 + 身份，
     * 仅人员模式按人员 id。
     *
     * @param left  人员
     * @param right 人员
     * @return true 表示同一参与人
     */
    public static boolean sameOperator(IFlowOperator left, IFlowOperator right) {
        if (left == null || right == null) {
            return false;
        }
        return matches(OperatorKey.of(left), OperatorKey.of(right));
    }
}
