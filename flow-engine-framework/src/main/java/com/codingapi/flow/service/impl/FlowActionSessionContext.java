package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSessionVerifyScope;
import com.codingapi.flow.session.FlowSession;
import lombok.Getter;

/**
 * 一次动作装载后的会话上下文。
 *
 * <p>由 {@link FlowActionSessionLoader} 统一装载，供正式办理与只读预检共用。
 */
@Getter
public class FlowActionSessionContext {

    private final FlowRecord flowRecord;
    private final IFlowAction flowAction;
    private final FlowAdvice flowAdvice;
    private final FlowSession flowSession;

    public FlowActionSessionContext(FlowRecord flowRecord,
                                    IFlowAction flowAction,
                                    FlowAdvice flowAdvice,
                                    FlowSession flowSession) {
        this.flowRecord = flowRecord;
        this.flowAction = flowAction;
        this.flowAdvice = flowAdvice;
        this.flowSession = flowSession;
    }

    /**
     * 按当前节点策略校验会话（正式提交口径：表单必填、意见必填、退回目标等）。
     */
    public void verifySession() {
        verifySession(FlowSessionVerifyScope.SUBMIT);
    }

    /**
     * 按指定校验范围校验会话。
     */
    public void verifySession(FlowSessionVerifyScope scope) {
        verifySession(scope, this.flowAction);
    }

    /**
     * 按指定校验范围与有效动作校验会话。
     *
     * <p>自定义动作实际执行时会委派给目标动作（如 PASS），预检需要按目标动作的业务校验口径
     * （例如业务表单必填）校验，同时仍跳过弹框输入项必填。
     */
    public void verifySession(FlowSessionVerifyScope scope, IFlowAction action) {
        this.flowSession.getCurrentNode().verifySession(this.flowSession, action, scope);
    }
}
