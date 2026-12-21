package com.codingapi.flow.service.impl;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.session.FlowAdvice;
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
     * 按当前节点策略校验会话（表单必填、意见必填、退回目标等）。
     */
    public void verifySession() {
        this.flowSession.getCurrentNode().verifySession(this.flowSession);
    }
}
