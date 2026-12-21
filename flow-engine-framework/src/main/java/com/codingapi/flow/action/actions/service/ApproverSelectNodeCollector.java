package com.codingapi.flow.action.actions.service;

import com.codingapi.flow.manager.FlowNodeState;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.ConditionNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.pojo.response.NodeOption;
import com.codingapi.flow.service.impl.OperatorAssignmentService;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.strategy.node.OperatorSelectType;

import java.util.ArrayList;
import java.util.List;

/**
 * 下游审批人设定（APPROVER_SELECT）需求收集器。
 *
 * <p>唯一真源：{@code PassAction} 提交时判断是否需要弹出审批人选人框，与只读预检接口
 * {@code FlowActionPrecheckService} 共用本收集器，保证「预检结果」与「实际提交的
 * OPERATOR_SELECT 响应」口径一致。
 *
 * <p>仅沿本次提交后实际会执行到的节点递归，避免把分支内不会执行的节点提前纳入提示：
 * <ul>
 *     <li>控制节点（条件、并行、包容、人工）：进入其下各分支，条件节点仅沿命中的分支（issue #200）</li>
 *     <li>分支节点：分支内是线性执行链，只检查排在最前的首个节点；
 *     分支内的后续节点由该分支上前一个节点提交时再提示</li>
 * </ul>
 */
public class ApproverSelectNodeCollector {

    private final FlowSession flowSession;

    /**
     * @param flowSession 当前流程会话
     */
    public ApproverSelectNodeCollector(FlowSession flowSession) {
        this.flowSession = flowSession;
    }

    /**
     * 收集本次提交下游需要审批人设定的节点。
     *
     * @param nextNodes 当前节点的下一节点列表（由 {@link FlowSession#matchNextNodes()} 按实际分支计算）
     * @return 需要审批人设定的节点选项列表；空列表表示无需选人
     */
    public List<NodeOption> collect(List<IFlowNode> nextNodes) {
        List<NodeOption> result = new ArrayList<>();
        if (nextNodes == null) {
            return result;
        }
        for (IFlowNode nextNode : nextNodes) {
            collectNode(nextNode, result);
        }
        return result;
    }

    private void collectNode(IFlowNode node, List<NodeOption> result) {
        OperatorSelectType selectType = node.strategyManager().getOperatorSelectType();
        if (selectType == OperatorSelectType.APPROVER_SELECT) {
            // 兼容存量 map、含身份的新字段，以及发起时已落库的分配（issue #288 衍生 / #292）
            if (!new OperatorAssignmentService(flowSession).hasAssignment(node.getId())) {
                List<IFlowOperator> range = node.strategyManager()
                        .loadOperatorRange(flowSession.updateSession(node));
                result.add(new NodeOption(node, range));
            }
        }
        List<IFlowNode> blocks = node.blocks();
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        FlowNodeState nodeState = new FlowNodeState(node);
        if (nodeState.isBlockNode()) {
            // 控制节点：递归进入各分支；条件节点仅沿实际命中的分支递归，
            // 避免把不会执行的分支中的审批人设定节点误加入提示（issue #200）
            if (node instanceof ConditionNode) {
                blocks = blocks.get(0).filterBranches(blocks, flowSession);
            }
            for (IFlowNode block : blocks) {
                collectNode(block, result);
            }
        } else if (nodeState.isBranchNode()) {
            // 分支节点：仅检查分支的首个节点，分支内后续节点由前序节点提交时再提示（issue #231）
            for (IFlowNode firstNode : nodeState.getFirstBlocks()) {
                collectNode(firstNode, result);
            }
        }
    }
}
