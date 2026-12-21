package com.codingapi.flow.session;

/**
 * 会话校验范围。
 *
 * <p>显式表达「正式提交」与「只读预检」两条路径的校验口径差异，避免复制一套校验代码：
 * 预检跳过弹框输入字段（审批意见、签名）的必填校验，其余权限、状态、动作、业务表单等校验与提交保持一致。
 */
public enum FlowSessionVerifyScope {

    /**
     * 正式提交：校验全部节点与动作要求（含意见必填、签名必填）。
     */
    SUBMIT,

    /**
     * 只读预检：跳过意见必填、签名必填等弹框输入字段校验。
     */
    PRECHECK;

    /**
     * 是否校验弹框输入字段（意见、签名）的必填要求。
     */
    public boolean requiresConfirmInputs() {
        return this == SUBMIT;
    }
}
