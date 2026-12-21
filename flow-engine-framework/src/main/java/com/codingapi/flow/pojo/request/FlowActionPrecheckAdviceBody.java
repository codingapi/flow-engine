package com.codingapi.flow.pojo.request;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.pojo.body.FlowAdviceBody;
import com.codingapi.flow.pojo.body.IFlowActionAdvice;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 流程动作预检的审批意见。
 *
 * <p>字段与 {@link FlowAdviceBody} 对齐（仅保留影响分支选择、权限与校验的字段），
 * 但**不接收** {@code operatorSelectMap} / {@code operatorSelectOperators}：
 * 预检只回答「本次提交还需要为哪些下游节点设定审批人」，不接受也不使用本次选择结果。
 */
@Data
@NoArgsConstructor
public class FlowActionPrecheckAdviceBody implements IFlowActionAdvice {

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
     * 操作者身份标识，为空表示默认身份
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


    public FlowActionPrecheckAdviceBody(String actionId, String advice, long operatorId) {
        this.actionId = actionId;
        this.advice = advice;
        this.operatorId = operatorId;
    }

    public void verify() {
        if (actionId == null || actionId.isEmpty()) {
            throw FlowValidationException.required("actionId");
        }
        if (operatorId <= 0) {
            throw FlowValidationException.required("operatorId");
        }
        // 与办理接口保持同一校验口径：审批意见长度超限直接拒绝
        if (StringUtils.hasText(advice) && advice.trim().length() > FlowAdviceBody.ADVICE_MAX_LENGTH) {
            throw FlowValidationException.tooLong("advice", FlowAdviceBody.ADVICE_MAX_LENGTH);
        }
    }
}
