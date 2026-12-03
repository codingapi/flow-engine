package com.codingapi.flow.operator;

/**
 * 操作者标识二元组 {@code (人员id, 身份)}（issue #288 衍生 / #292）。
 *
 * <p>同一个人员可以以不同身份参与流程，因此凡是「指向某个参与人」的持久化数据或批量参数，
 * 都不能只保存人员 id。该类型用于人员分配（发起人设定 / 审批人设定）等需要显式携带身份的场景。
 *
 * <p>本类是「参与人」这一概念的<b>唯一载体</b>（见 {@code docs/capabilities/flow-engine-framework/operator-identity.md}）：
 * <ul>
 *     <li>{@link #matches(OperatorKey, OperatorIdentityMatchMode)} —— 「是否同一个人」的唯一判定入口；</li>
 *     <li>{@link #key(OperatorIdentityMatchMode)} —— 参与人键（缓存键 / Map 键 / 去重键）的唯一生成点；</li>
 *     <li>{@link #identityEquals(String)} —— 身份相等的唯一判定入口。</li>
 * </ul>
 * 禁止在业务代码里内联 {@code userId == ... && identity.equals(...)}，也禁止自行拼接参与人键。
 *
 * <p>身份统一经 {@link OperatorIdentity#of(String)} 归一化，{@code null} 与空串等价；
 * 归一化在紧凑构造中完成，因此 {@link #equals(Object)} 即是「严格口径下是否为同一参与人」。
 *
 * @param operatorId 人员 id
 * @param identity   身份标识（默认身份为空串）
 */
public record OperatorKey(long operatorId, String identity) {

    /**
     * 参与人键中人员 id 与身份的分隔符。
     *
     * <p>选用不可见控制字符：身份来自请求头，可能未经 {@link OperatorIdentity#validate()} 校验，
     * 因此键的分隔符必须取「业务身份永远不可能包含」的字符，避免 {@code (1,"a#b")} 与 {@code (1,"a")} 撞键。
     * 该常量是本仓库唯一的分隔符声明，其它类不得再声明自己的分隔符。
     */
    static final String KEY_SEPARATOR = "\u0001";

    /**
     * 紧凑构造：身份统一归一化，保证 {@code null} 与空串等价
     */
    public OperatorKey {
        identity = OperatorIdentity.of(identity).value();
    }

    /**
     * 构建操作者标识
     *
     * @param operatorId 人员 id
     * @param identity   身份标识，{@code null} 与空串等价
     * @return 操作者标识
     */
    public static OperatorKey of(long operatorId, String identity) {
        return new OperatorKey(operatorId, identity);
    }

    /**
     * 构建默认身份的操作者标识
     *
     * @param operatorId 人员 id
     * @return 操作者标识
     */
    public static OperatorKey ofDefault(long operatorId) {
        return new OperatorKey(operatorId, OperatorIdentity.DEFAULT.value());
    }

    /**
     * 由流程参与人构建操作者标识
     *
     * @param operator 流程参与人，不能为空
     * @return 操作者标识
     */
    public static OperatorKey of(IFlowOperator operator) {
        return new OperatorKey(operator.getUserId(), operator.getIdentity());
    }

    /**
     * 判断是否为同一个参与人（唯一的「同一个人」判定入口）。
     *
     * <p>口径由匹配模式决定：{@link OperatorIdentityMatchMode#STRICT} 要求人员与身份同时一致；
     * {@link OperatorIdentityMatchMode#USER_ONLY} 只比较人员 id。
     *
     * @param other 另一个参与人标识
     * @param mode  匹配模式
     * @return true 表示同一参与人
     */
    public boolean matches(OperatorKey other, OperatorIdentityMatchMode mode) {
        if (other == null) {
            return false;
        }
        return mode.match(this, other);
    }

    /**
     * 身份是否等于给定值（唯一的身份相等入口，与人员 id 无关）。
     *
     * @param otherIdentity 待比较的身份，{@code null} 与空串等价
     * @return true 表示同一身份
     */
    public boolean identityEquals(String otherIdentity) {
        return identity.equals(OperatorIdentity.of(otherIdentity).value());
    }

    /**
     * 参与人键（缓存键 / Map 键 / 去重键的唯一生成点，严格口径）。
     *
     * @return {@code 人员id + 分隔符 + 身份}
     */
    public String key() {
        return key(OperatorIdentityMatchMode.STRICT);
    }

    /**
     * 按匹配模式生成参与人键。
     *
     * <p>{@link OperatorIdentityMatchMode#USER_ONLY} 下同一个人只算一个参与人，键退化为人员 id；
     * 严格口径下按 {@code (人员id, 身份)} 区分。调用方不得自行判断模式后拼键。
     *
     * @param mode 匹配模式
     * @return 参与人键
     */
    public String key(OperatorIdentityMatchMode mode) {
        if (!mode.identityDistinguishes()) {
            return String.valueOf(operatorId);
        }
        return operatorId + KEY_SEPARATOR + identity;
    }
}
