package com.codingapi.flow.pojo.body;

import com.codingapi.flow.operator.OperatorKey;

import java.util.List;
import java.util.Map;

/**
 * 动作审批意见的统一读取契约。
 *
 * <p>正式办理（{@link FlowAdviceBody}）与只读预检（
 * {@link com.codingapi.flow.pojo.request.FlowActionPrecheckAdviceBody}）共用同一份字段定义，
 * 由 {@link com.codingapi.flow.session.FlowAdvice#from} 统一转换为会话审批意见，
 * 避免新增意见字段时两条路径漂移。预检不接收操作人手动选择字段，默认返回 {@code null}。
 */
public interface IFlowActionAdvice {

    /**
     * 流程动作 id
     */
    String getActionId();

    /**
     * 审批意见
     */
    String getAdvice();

    /**
     * 人工选择分支节点 id
     */
    String getManualNodeId();

    /**
     * 签名 key
     */
    String getSignKey();

    /**
     * 操作人 id
     */
    long getOperatorId();

    /**
     * 操作人身份标识
     */
    String getOperatorIdentity();

    /**
     * 退回目标节点 id
     */
    String getBackNodeId();

    /**
     * 转办人员 id 列表
     */
    List<Long> getForwardOperatorIds();

    /**
     * 操作人手动选择映射（节点 id -> 操作人 id 列表）
     */
    default Map<String, List<Long>> getOperatorSelectMap() {
        return null;
    }

    /**
     * 携带身份的操作人手动选择映射（节点 id -> 操作人列表）
     */
    default Map<String, List<OperatorKey>> getOperatorSelectOperators() {
        return null;
    }
}
