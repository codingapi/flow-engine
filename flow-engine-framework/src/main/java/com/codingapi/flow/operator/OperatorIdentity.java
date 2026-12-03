package com.codingapi.flow.operator;

import com.codingapi.flow.exception.FlowValidationException;

/**
 * 身份标识归一化工具。
 *
 * <p>流程引擎不解释身份标识的业务语义，只做透传、存储与比较。为了让「存量数据」与
 * 「未启用多身份的业务」保持完全一致的行为，统一约定：
 * <ul>
 *     <li>{@code null} 与空串等价，均视为「默认身份」；</li>
 *     <li>所有身份读取、写入、比较前都必须经过 {@link #normalize(String)}，禁止直接使用原始值比较；</li>
 *     <li>默认身份的存取不改变既有数据格式（例如待办合并键在默认身份下保持历史格式）。</li>
 * </ul>
 *
 * @see IFlowOperator#getIdentity()
 */
public final class OperatorIdentity {

    /**
     * 默认身份标识
     */
    public static final String DEFAULT = "";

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

    /**
     * 当前身份的请求头名称（issue #301）。
     *
     * <p>身份是请求上下文，不应放在 query 中：引擎的查询接口用 {@code SearchRequest} 接收请求，
     * 会把所有 query 参数当作实体过滤字段解析，多一个 {@code operatorIdentity} 就会抛
     * {@code Field operatorIdentity not found in class hierarchy}。
     *
     * <p>为兼容旧前端与 curl 直连，服务端仍保留 query 读取，但请求头优先。
     */
    public static final String HEADER_OPERATOR_IDENTITY = "X-Operator-Identity";

    /**
     * 查询身份范围的请求头名称，取值 {@code ALL} / {@code LOCKED}（issue #301）
     */
    public static final String HEADER_IDENTITY_SCOPE = "X-Identity-Scope";

    /**
     * 是否锁定身份查询的请求头名称，取值 {@code true} / {@code false}（issue #301）
     */
    public static final String HEADER_LOCK_IDENTITY = "X-Lock-Identity";

    private OperatorIdentity() {
    }

    /**
     * 选取身份原始值：请求头优先，其次请求参数（issue #301）。
     *
     * @param headerValue      请求头中的原始值，未携带时为 {@code null}
     * @param parameterValue   请求参数中的原始值
     * @param parameterPresent 请求参数是否显式出现（区分「未传」与「传了空串」）
     * @return 原始值；两者都未携带时返回 {@code null}
     */
    public static String pick(String headerValue, String parameterValue, boolean parameterPresent) {
        if (headerValue != null) {
            return headerValue;
        }
        return parameterPresent ? parameterValue : null;
    }

    /**
     * 归一化身份标识：null 转为空串，其余原样返回。
     *
     * @param identity 原始身份标识
     * @return 归一化后的身份标识，不为 null
     */
    public static String normalize(String identity) {
        return identity == null ? DEFAULT : identity;
    }

    /**
     * 校验并归一化身份标识（写入 / 落库前调用）。
     *
     * <p>约束：
     * <ul>
     *     <li>长度不超过 {@link #MAX_LENGTH}，与 DDL 列宽一致；</li>
     *     <li>不允许包含 {@link #RESERVED_KEY_MARK}，否则与待办合并键的后缀语义冲突；</li>
     *     <li>不允许包含控制字符，避免污染内部以控制字符拼接的缓存键。</li>
     * </ul>
     *
     * @param identity 原始身份标识，{@code null} 与空串等价（默认身份）
     * @return 归一化后的身份标识
     * @throws FlowValidationException 身份标识不合法
     */
    public static String validate(String identity) {
        String normalized = normalize(identity);
        if (normalized.length() > MAX_LENGTH) {
            throw FlowValidationException.operatorIdentityTooLong(normalized.length(), MAX_LENGTH);
        }
        if (normalized.contains(RESERVED_KEY_MARK)) {
            throw FlowValidationException.operatorIdentityInvalid(RESERVED_KEY_MARK);
        }
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (Character.isISOControl(c)) {
                throw FlowValidationException.operatorIdentityInvalid("\\u" + Integer.toHexString(c));
            }
        }
        return normalized;
    }

    /**
     * 是否为默认身份（null 或空串）。
     *
     * @param identity 身份标识
     * @return true 表示默认身份
     */
    public static boolean isDefault(String identity) {
        return normalize(identity).isEmpty();
    }

    /**
     * 读取操作者的身份标识，操作者为 null 时返回默认身份。
     *
     * @param operator 流程参与用户
     * @return 归一化后的身份标识
     */
    public static String of(IFlowOperator operator) {
        return operator == null ? DEFAULT : normalize(operator.getIdentity());
    }

    /**
     * 判断两个身份标识是否相同（null 安全）。
     *
     * @param left  身份标识
     * @param right 身份标识
     * @return true 表示同一身份
     */
    public static boolean same(String left, String right) {
        return normalize(left).equals(normalize(right));
    }
}
