package com.codingapi.flow.action.actions.service;

import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.ManualNode;
import com.codingapi.flow.pojo.response.NodeOption;
import com.codingapi.flow.session.FlowSession;

import java.util.List;

/**
 * 人工节点分支选择需求判定器。
 *
 * <p>唯一真源：{@code PassAction} 与只读预检共用，保证「唯一直接下游为人工节点且本次
 * 尚未选择分支」时，两者都先在第一步提示人工分支选择（{@code MANUAL_NODE_SELECT}），
 * 而不是把各人工分支内的审批人设定节点全部提前收集出来。
 */
public class ManualNodeSelectResolver {

    private final FlowSession flowSession;

    public ManualNodeSelectResolver(FlowSession flowSession) {
        this.flowSession = flowSession;
    }

    /**
     * 判断本次提交第一步是否需要人工选择下级分支。
     *
     * @param nextNodes 当前节点按实际分支计算出的下一节点列表
     * @return 需要人工选择分支时返回可选分支节点列表（与 {@code PassAction} 返回一致）；
     * 否则返回 {@code null}
     */
    public List<NodeOption> resolve(List<IFlowNode> nextNodes) {
        if (nextNodes == null || nextNodes.size() != 1) {
            return null;
        }
        IFlowNode nextNode = nextNodes.get(0);
        if (!nextNode.getType().equalsIgnoreCase(ManualNode.NODE_TYPE)) {
            return null;
        }
        IFlowNode manualNode = flowSession.getAdvice().getManualNode();
        if (manualNode != null || nextNode.blocks() == null) {
            return null;
        }
        return nextNode.blocks().stream().map(NodeOption::new).toList();
    }
}
