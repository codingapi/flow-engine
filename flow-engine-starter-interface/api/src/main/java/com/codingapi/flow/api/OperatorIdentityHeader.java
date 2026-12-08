package com.codingapi.flow.api;

/**
 * 身份请求头契约（issue #301 / #311 P5）。
 *
 * <p>身份是请求上下文，不属于领域模型：领域只认识 {@code OperatorIdentity} 值，
 * 不知道它是从请求头还是别处来的。因此「读哪个头、头与 query 谁优先」这类约定放在接入层。
 *
 * <p>为什么不放 query 参数：引擎的查询接口用 {@code SearchRequest} 接收请求，
 * 会把所有 query 参数当作实体过滤字段解析，多一个 {@code operatorIdentity} 就会抛
 * {@code Field operatorIdentity not found in class hierarchy}。
 *
 * <p>为兼容旧前端与 curl 直连，服务端仍保留 query 读取，但请求头优先。
 */
public final class OperatorIdentityHeader {

    /**
     * 当前身份的请求头名称
     */
    public static final String OPERATOR_IDENTITY = "X-Operator-Identity";

    /**
     * 查询身份范围的请求头名称，取值 {@code ALL} / {@code LOCKED}
     */
    public static final String IDENTITY_SCOPE = "X-Identity-Scope";

    /**
     * 是否锁定身份查询的请求头名称，取值 {@code true} / {@code false}
     */
    public static final String LOCK_IDENTITY = "X-Lock-Identity";

    private OperatorIdentityHeader() {
    }

    /**
     * 选取身份原始值：请求头优先，其次请求参数。
     *
     * @param headerValue      请求头中的原始值，未携带时为 {@code null}
     * @param parameterValue   请求参数中的原始值
     * @param parameterPresent 请求参数是否显式出现（区分「未传」与「传了空串」）
     * @return 原始值；两者都未携带时返回 {@code null}
     */
    public static String resolve(String headerValue, String parameterValue, boolean parameterPresent) {
        if (headerValue != null) {
            return headerValue;
        }
        return parameterPresent ? parameterValue : null;
    }
}
