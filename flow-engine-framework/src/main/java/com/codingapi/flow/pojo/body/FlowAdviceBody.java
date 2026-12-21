package com.codingapi.flow.pojo.body;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.FlowSession;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * 流程审批意见
 */
@Data
@NoArgsConstructor
public class FlowAdviceBody implements IFlowActionAdvice {

    /**
     * 审批意见最大长度（与前端默认 maxLength 保持一致）
     */
    public static final int ADVICE_MAX_LENGTH = 500;

    /**
     * 流程动作
     */
    private String actionId;
    /**
     * 审批意见
     */
    private String advice;

    /**
     * 人工选择节点
     */
    private String manualNodeId;

    /**
     * 签名key
     */
    private String signKey;
    /**
     * 操作者
     */
    private long operatorId;

    /**
     * 操作者身份标识（issue #288）
     * <p>同一人员可能以不同身份审批同一流程，框架只透传该标识；为空表示默认身份。
     *
     * @see com.codingapi.flow.operator.OperatorIdentity
     */
    private String operatorIdentity;

    /**
     * 退回节点
     */
    private String backNodeId;

    /**
     * 转办人员
     */
    private List<Long> forwardOperatorIds;

    /**
     * 操作人手动选择映射（节点ID -> 操作人ID列表）
     * <p>存量字段，仅表达人员 id（默认身份）。
     */
    private Map<String, List<Long>> operatorSelectMap;

    /**
     * 操作人手动选择映射，携带身份（issue #288 衍生 / #292）
     * <p>节点ID -> 选定操作人列表，每项为 {@code (人员id, 身份)}，优先于 {@link #operatorSelectMap}。
     */
    private Map<String, List<OperatorKey>> operatorSelectOperators;


    public FlowAdviceBody(String actionId, String advice, long operatorId) {
        this.actionId = actionId;
        this.advice = advice;
        this.operatorId = operatorId;
    }


    public FlowAdviceBody(FlowSession flowSession) {
        this.actionId = flowSession.getCurrentAction().id();
        this.advice = flowSession.getAdvice().getAdvice();
        this.operatorId = flowSession.getCurrentOperator().getUserId();
        this.operatorIdentity = OperatorIdentity.of(flowSession.getCurrentOperator()).value();
        this.signKey = flowSession.getAdvice().getSignKey();
        this.backNodeId = flowSession.getAdvice().getBackNode() != null ? flowSession.getAdvice().getBackNode().getId() : null;
        this.manualNodeId = flowSession.getAdvice().getManualNode() != null ? flowSession.getAdvice().getManualNode().getId() : null;
        this.forwardOperatorIds = flowSession.getAdvice().getForwardOperators() != null ? flowSession.getAdvice().getForwardOperators().stream().map(IFlowOperator::getUserId).toList() : null;
        this.operatorSelectMap = flowSession.getAdvice().getOperatorSelectMap();
        this.operatorSelectOperators = flowSession.getAdvice().getOperatorSelectOperators();
    }


    public FlowAdviceBody(String actionId, long operatorId) {
        this(actionId, null, operatorId);
    }

    public void verify() {
        if (actionId == null || actionId.isEmpty()) {
            throw FlowValidationException.required("actionId");
        }
        if (operatorId <= 0) {
            throw FlowValidationException.required("operatorId");
        }
        // 审批意见长度校验：超长会破坏列表与详情展示，且不同宿主字段长度不一致
        if (StringUtils.hasText(advice) && advice.trim().length() > ADVICE_MAX_LENGTH) {
            throw FlowValidationException.tooLong("advice", ADVICE_MAX_LENGTH);
        }
    }
}
