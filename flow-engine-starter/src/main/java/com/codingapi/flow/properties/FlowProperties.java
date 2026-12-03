package com.codingapi.flow.properties;

import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 流程引擎配置（issue #297）。
 *
 * <p>配置前缀 {@code codingapi.flow}，启动时由 {@code AutoConfiguration} 写入框架层的
 * {@link com.codingapi.flow.operator.OperatorIdentityContext}。
 *
 * <p>示例（{@code application.properties}）：
 * <pre>
 * # 不限制身份模式（默认）：同一个人换身份仍可办理自己的待办
 * codingapi.flow.identity.match-mode=USER_ONLY
 * # 严格模式：办理时要求人员与身份都匹配
 * codingapi.flow.identity.match-mode=STRICT
 * </pre>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "codingapi.flow")
public class FlowProperties {

    /**
     * 身份相关配置
     */
    private Identity identity = new Identity();

    @Getter
    @Setter
    public static class Identity {

        /**
         * 身份匹配模式，默认 {@link OperatorIdentityMatchMode#USER_ONLY}。
         *
         * <p>身份只用于脚本执行与留痕，不作为「同一个人能否办理自己待办」的限制。
         * 如需恢复 #288 的严格语义（人员 + 身份都必须一致），显式配置为 {@code STRICT}。
         */
        private OperatorIdentityMatchMode matchMode = OperatorIdentityMatchMode.USER_ONLY;
    }
}
