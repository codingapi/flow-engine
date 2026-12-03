package com.codingapi.flow.service.impl;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.operator.OperatorSelections;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.workflow.Workflow;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 操作人分配服务。
 *
 * <p>职责：发起人设定 / 审批人设定时，校验并落库操作人分配；节点配置了可选人员范围时，
 * 校验所选人员是否越界。
 *
 * <p>依赖（流程会话、仓储、工作流）经构造注入：分配总是发生在「某次流程操作」之内，
 * 会话就是这个操作的上下文，因此不需要每次调用再传一遍。
 *
 * <p>两个公有入口各对应一个动作：
 * <ul>
 *     <li>{@link #hasAssignment(String)} —— 该节点是否已经设定操作人；</li>
 *     <li>{@link #assign(String)} —— 校验并保存本次分配。</li>
 * </ul>
 * 「携带身份的分配优先于仅人员 id 的分配」这条规则收在 {@link #selections()} 里，
 * 调用方不再自己 if/else 二选一。
 */
public class OperatorAssignmentService {

    private final FlowSession session;

    /**
     * @param session 当前流程会话，分配所依据的上下文
     */
    public OperatorAssignmentService(FlowSession session) {
        this.session = session;
    }

    /**
     * 判断指定节点是否已经设定操作人（issue #288 衍生 / #292）。
     *
     * <p>三种来源任一非空即视为已设定：
     * <ol>
     *     <li>本次意见携带的存量 {@code operatorSelectMap}；</li>
     *     <li>本次意见携带的 {@code operatorSelectOperators}（含身份）；</li>
     *     <li>此前（典型为发起时）已持久化的节点分配关系。</li>
     * </ol>
     * 只检查第 1 项会把「发起时预置的分配」和「按身份设定的分配」误判为未设定，
     * 使 {@code PassAction} 反复返回 OPERATOR_SELECT，流程停滞在开始节点。
     *
     * @param nodeId 节点 ID
     * @return 是否已设定操作人
     */
    public boolean hasAssignment(String nodeId) {
        if (currentSelections().hasSelection(nodeId)) {
            return true;
        }
        FlowRecord currentRecord = session.getCurrentRecord();
        if (currentRecord == null || currentRecord.getProcessId() == null) {
            return false;
        }
        List<OperatorKey> assigned = session.getRepositoryHolder()
                .findAssignedOperators(currentRecord.getProcessId(), nodeId);
        return assigned != null && !assigned.isEmpty();
    }

    /**
     * 校验并保存本次操作人分配。
     *
     * <p>数量校验：节点配置了最大可选人数（maxOperatorCount ≥ 0）时，所选人数超过上限则抛出异常。
     * 当目标节点配置了可选人员范围（范围非空）时，校验所选人员是否全部落在范围内，越界则抛出异常；
     * 范围为空（未配置脚本或脚本执行结果为空）表示不限范围，跳过校验。
     *
     * <p>同一人员的两个身份是两项参与人，不做合并；完全相同的 {@code (人员id, 身份)} 会被去重。
     *
     * @param processId  流程实例 ID
     * @param selections 本次请求的选择集合（发起与办理两条路径来源不同，因此显式传入）
     */
    public void assign(String processId, OperatorSelections selections) {
        if (selections == null || selections.isEmpty()) {
            return;
        }
        Workflow workflow = session.getWorkflow();
        IRepositoryHolder repositoryHolder = session.getRepositoryHolder();
        for (String nodeId : selections.nodeIds()) {
            List<OperatorKey> selected = selections.of(nodeId).stream().distinct().toList();
            if (selected.isEmpty()) {
                continue;
            }
            IFlowNode node = workflow.getFlowNode(nodeId);
            // 校验可选人数上限（-1 表示不限制）
            int maxOperatorCount = node.strategyManager().getMaxOperatorCount();
            if (maxOperatorCount >= 0 && selected.size() > maxOperatorCount) {
                throw FlowValidationException.operatorCountExceeded(nodeId, maxOperatorCount);
            }
            List<IFlowOperator> range = node.strategyManager()
                    .loadOperatorRange(session.updateSession(node));
            if (range != null && !range.isEmpty()) {
                // 范围校验按人员 id 判定：范围表达的是「可选哪些人」，不区分身份
                Set<Long> allowedIds = range.stream()
                        .map(IFlowOperator::getUserId)
                        .collect(Collectors.toSet());
                for (OperatorKey operator : selected) {
                    if (!allowedIds.contains(operator.operatorId())) {
                        throw FlowValidationException.operatorOutOfRange(nodeId);
                    }
                }
            }
            repositoryHolder.saveOperatorAssignments(processId, nodeId, selected);
        }
    }

    /**
     * 会话当前携带的选择（办理路径的会话一定带意见；发起路径可能没有）
     */
    private OperatorSelections currentSelections() {
        FlowAdvice advice = session.getAdvice();
        if (advice == null) {
            return OperatorSelections.empty();
        }
        return OperatorSelections.of(advice.getOperatorSelectOperators(), advice.getOperatorSelectMap());
    }
}
