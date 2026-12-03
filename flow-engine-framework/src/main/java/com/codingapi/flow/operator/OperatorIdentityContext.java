package com.codingapi.flow.operator;

/**
 * 身份匹配上下文（原 {@code OperatorIdentityPolicy}，issue #297 / #311 P3）。
 *
 * <p>它只做两件事：<b>持有当前生效的匹配模式</b>，并把该模式传给
 * {@link OperatorKey#matches(OperatorKey, OperatorIdentityMatchMode)}。
 * 判定逻辑不在这里——比较规则只有 {@link OperatorKey} 一个定义点。
 *
 * <p>命名说明：这里没有「策略」——策略是 {@link OperatorIdentityMatchMode}，它自己回答怎么比；
 * 本类是<b>可变全局配置</b>，属于 Context。原先叫 {@code Policy} 会让人以为可以扩展判定规则，
 * 实际只能换一个开关。
 *
 * <p>模式由 starter 在启动时按配置写入（{@code codingapi.flow.identity.match-mode}，
 * starter 侧默认 {@code USER_ONLY}）；只使用 framework 的接入方不配置时保持 {@code STRICT}。
 *
 * <p>框架不依赖 Spring，因此配置只能通过这个单例传递。可变全局状态是它唯一的代价，
 * 因此不提供 {@code reset()} 这类「测试专用」入口——测试直接用 {@link #use} 显式设定与还原。
 *
 * @see OperatorIdentityMatchMode
 */
public final class OperatorIdentityContext {

    private static final OperatorIdentityContext INSTANCE = new OperatorIdentityContext();

    private volatile OperatorIdentityMatchMode matchMode = OperatorIdentityMatchMode.STRICT;

    private OperatorIdentityContext() {
    }

    /**
     * 全局唯一实例
     *
     * @return 上下文实例
     */
    public static OperatorIdentityContext getInstance() {
        return INSTANCE;
    }

    /**
     * 当前生效的匹配模式。
     *
     * @return 匹配模式，不为 null
     */
    public OperatorIdentityMatchMode matchMode() {
        return matchMode;
    }

    /**
     * 切换匹配模式，{@code null} 表示回到框架默认（严格模式）。
     *
     * @param mode 匹配模式
     */
    public void use(OperatorIdentityMatchMode mode) {
        this.matchMode = mode == null ? OperatorIdentityMatchMode.STRICT : mode;
    }

    /**
     * 判断两个参与人标识是否为同一参与人。
     *
     * @param current 当前参与人，{@code null} 表示无操作者，直接判定为不匹配
     * @param target  目标参与人
     * @return true 表示同一参与人
     */
    public boolean matches(OperatorKey current, OperatorKey target) {
        if (current == null) {
            return false;
        }
        return current.matches(target, matchMode);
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
    public boolean sameOperator(IFlowOperator left, IFlowOperator right) {
        if (left == null || right == null) {
            return false;
        }
        return matches(OperatorKey.of(left), OperatorKey.of(right));
    }
}
