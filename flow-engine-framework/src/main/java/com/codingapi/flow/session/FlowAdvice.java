package com.codingapi.flow.session;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.pojo.body.IFlowActionAdvice;
import com.codingapi.flow.workflow.Workflow;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * 审批意见
 */
@Data
@NoArgsConstructor
public class FlowAdvice {

    /**
     * 审批动作
     */
    private IFlowAction action;

    /**
     * 审批意见
     */
    private String advice;
    /**
     * 签名key
     */
    private String signKey;

    /**
     * 人工选择节点
     */
    private IFlowNode manualNode;

    /**
     * 退回节点
     */
    private IFlowNode backNode;

    /**
     * 转办人员
     */
    private List<IFlowOperator> forwardOperators;

    /**
     * 操作人手动选择映射（节点ID -> 操作人ID列表）
     * 用于 INITIATOR_SELECT / APPROVER_SELECT 模式
     * <p>存量字段，仅表达人员 id（默认身份）。
     */
    private Map<String, List<Long>> operatorSelectMap;

    /**
     * 操作人手动选择映射，携带身份（节点ID -> 选定的操作人列表，issue #288 衍生 / #292）
     * <p>每项为 {@code (人员id, 身份)}，优先于 {@link #operatorSelectMap}。
     */
    private Map<String, List<OperatorKey>> operatorSelectOperators;


    public FlowAdvice(String advice) {
        this.advice = advice;
    }

    public static FlowAdvice nullFlowAdvice() {
        return new FlowAdvice();
    }

    /**
     * 由动作审批意见统一构建会话审批意见。
     *
     * <p>正式办理与只读预检共用该方法，避免新增意见字段时两条路径漂移；
     * 预检审批意见不含操作人选择字段，其默认返回 {@code null}。
     *
     * @param workflow 流程设计
     * @param flowAction 流程动作
     * @param advice 动作审批意见
     * @return 会话审批意见
     */
    public static FlowAdvice from(Workflow workflow, IFlowAction flowAction, IFlowActionAdvice advice) {
        FlowAdvice flowAdvice = new FlowAdvice();
        flowAdvice.setAdvice(advice.getAdvice());
        flowAdvice.setSignKey(advice.getSignKey());
        flowAdvice.setAction(flowAction);
        if (advice.getForwardOperatorIds() != null && !advice.getForwardOperatorIds().isEmpty()) {
            flowAdvice.setForwardOperators(GatewayContext.getInstance().findByIds(advice.getForwardOperatorIds()));
        }
        if (StringUtils.hasText(advice.getBackNodeId())) {
            flowAdvice.setBackNode(workflow.getFlowNode(advice.getBackNodeId()));
        }
        if (StringUtils.hasText(advice.getManualNodeId())) {
            flowAdvice.setManualNode(workflow.getFlowNode(advice.getManualNodeId()));
        }

        // 传递操作人手动选择映射（含身份，issue #288 衍生 / #292）
        flowAdvice.setOperatorSelectMap(advice.getOperatorSelectMap());
        flowAdvice.setOperatorSelectOperators(advice.getOperatorSelectOperators());
        return flowAdvice;
    }
}
