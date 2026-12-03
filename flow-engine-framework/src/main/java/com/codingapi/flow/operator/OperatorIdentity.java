package com.codingapi.flow.operator;

import com.codingapi.flow.exception.FlowValidationException;

import java.util.Objects;

/**
 * 身份标识（值对象）。
 *
 * <p>流程引擎不解释身份的业务语义，只做透传、存储与比较。为了让「存量数据」与
 * 「未启用多身份的业务」保持完全一致的行为，统一约定：
 * <ul>
 *     <li>{@code null} 与空串等价，均视为 {@link #DEFAULT 默认身份}；</li>
 *     <li>所有身份读取、写入、比较前都必须经过本类型（{@link #of(String)} 完成归一化），禁止直接比较原始值；</li>
 *     <li>默认身份的存取不改变既有数据格式（例如待办合并键在默认身份下保持历史格式）。</li>
 * </ul>
 *
 * <p>本类型是身份的唯一载体：{@link #of} 构造、{@link #value()} 取值、
 * {@link #same(OperatorIdentity)} / {@link #equals(Object)} 判等、{@link #validate()} 校验。
 * 原先散在静态方法上的 {@code normalize / isDefault / same / validate}
 * 已收为实例语义，身份不再是一个「可以随处比较的字符串」。
 *
 * <p>HTTP 请求头解析不在本类——那是接入层契约，
 * 见 {@code com.codingapi.flow.api.OperatorIdentityHeader}。
 *
 * @see IFlowOperator#getIdentity()
 * @see OperatorKey
 */
public final class OperatorIdentity {

    /**
     * 默认身份（{@code null} 与空串归一化后的结果）
     */
    public static final OperatorIdentity DEFAULT = new OperatorIdentity("");

    /**
     * 身份标识最大长度，与 DDL（{@code VARCHAR(64)}）保持一致。
     *
     * <p>实体列宽与本常量对齐，避免「自动建表 255 / 手工建表 64」两种环境行为不一致导致截断。
     */
    public static final int MAX_LENGTH = 64;

    /**
     * 身份保留字符：供各类「身份参与拼接」的键格式使用（当前为待办合并键的身份后缀）。
     *
     * <p>身份本身不允许包含该字符，否则「身份」与「键后缀」语义无法区分。
     * 该常量是本仓库唯一声明，键模型（{@code TodoMergeKey}）引用它，不再各自声明。
     */
    public static final String RESERVED_KEY_MARK = "#";

    private final String value;

    private OperatorIdentity(String value) {
        this.value = value;
    }

    /**
     * 由原始值构造身份，{@code null} 与空串归一化为 {@link #DEFAULT}。
     *
     * @param raw 原始身份标识
     * @return 身份值对象，不为 {@code null}
     */
    public static OperatorIdentity of(String raw) {
        if (raw == null || raw.isEmpty()) {
            return DEFAULT;
        }
        return new OperatorIdentity(raw);
    }

    /**
     * 读取操作者的身份，操作者为 {@code null} 时返回默认身份。
     *
     * @param operator 流程参与用户，可为 {@code null}
     * @return 身份值对象
     */
    public static OperatorIdentity of(IFlowOperator operator) {
        return operator == null ? DEFAULT : of(operator.getIdentity());
    }

    /**
     * 身份原始值（已归一化，不为 {@code null}）。
     *
     * @return 身份标识，默认身份为空串
     */
    public String value() {
        return value;
    }

    /**
     * 是否为默认身份。
     *
     * @return true 表示默认身份（原 {@code null} 或空串）
     */
    public boolean isDefault() {
        return value.isEmpty();
    }

    /**
     * 校验身份是否可作为持久化值（写入 / 落库前调用）。
     *
     * <p>约束：
     * <ul>
     *     <li>长度不超过 {@link #MAX_LENGTH}，与 DDL 列宽一致；</li>
     *     <li>不允许包含 {@link #RESERVED_KEY_MARK}，否则与待办合并键的后缀语义冲突；</li>
     *     <li>不允许包含控制字符，避免污染内部以控制字符拼接的缓存键。</li>
     * </ul>
     *
     * @return 校验通过的自身，便于链式取值
     * @throws FlowValidationException 身份标识不合法
     */
    public OperatorIdentity validate() {
        if (value.length() > MAX_LENGTH) {
            throw FlowValidationException.operatorIdentityTooLong(value.length(), MAX_LENGTH);
        }
        if (value.contains(RESERVED_KEY_MARK)) {
            throw FlowValidationException.operatorIdentityInvalid(RESERVED_KEY_MARK);
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c)) {
                throw FlowValidationException.operatorIdentityInvalid("\\u" + Integer.toHexString(c));
            }
        }
        return this;
    }

    /**
     * 判断是否为同一身份（{@code null} 与空串等价由 {@link #of(String)} 保证）。
     *
     * @param other 另一个身份
     * @return true 表示同一身份
     */
    public boolean same(OperatorIdentity other) {
        return other != null && value.equals(other.value);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof OperatorIdentity that)) {
            return false;
        }
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
