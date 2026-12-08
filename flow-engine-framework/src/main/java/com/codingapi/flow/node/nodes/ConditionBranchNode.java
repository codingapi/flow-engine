package com.codingapi.flow.node.nodes;

import com.codingapi.flow.builder.BaseNodeBuilder;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.node.BaseFlowNode;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.NodeType;
import com.codingapi.flow.script.node.ConditionScript;
import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.session.FlowSession;
import lombok.Setter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 条件分支节点
 */
public class ConditionBranchNode extends BaseFlowNode {

    public static final String NODE_TYPE = NodeType.CONDITION_BRANCH.name();
    public static final String DEFAULT_NAME = "条件分支节点";

    /**
     * 条件脚本
     */
    @Setter
    private ConditionScript conditionScript;

    @Override
    public String getType() {
        return NODE_TYPE;
    }


    public static ConditionBranchNode defaultNode(){
        ConditionBranchNode conditionBranchNode = new ConditionBranchNode();
        conditionBranchNode.setId(FlowIDGeneratorGatewayContext.getInstance().generateNodeId());
        conditionBranchNode.setName(DEFAULT_NAME);
        conditionBranchNode.setOrder(0);
        conditionBranchNode.setActions(new ArrayList<>());
        conditionBranchNode.setStrategies(new ArrayList<>());
        conditionBranchNode.conditionScript = ConditionScript.defaultScript();
        return conditionBranchNode;
    }

    /**
     * 匹配条件
     */
    @Override
    public boolean handle(FlowSession request) {
        return conditionScript.execute(request);
    }

    @Override
    public List<IFlowNode> filterBranches(List<IFlowNode> nodeList, FlowSession flowSession) {
        List<IFlowNode> nodes = new ArrayList<>();
        for (IFlowNode node : nodeList) {
            if (node.handle(flowSession)) {
                nodes.add(node);
            }
        }
        // 获取最小order的节点
        nodes.sort(Comparator.comparingInt(IFlowNode::getOrder));
        if (!nodes.isEmpty()) {
            return nodes.subList(0, 1);
        }
        return nodes;
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = super.toMap();
        map.put("script", FlowScriptJsonContext.getInstance().toJsonValue(
                conditionScript.getScript(), "ConditionBranchNode#script"));
        return map;
    }

    public static ConditionBranchNode formMap(Map<String, Object> map) {
        ConditionBranchNode branchNode = BaseFlowNode.fromMap(map, ConditionBranchNode.class);
        Object script = map.get("script");
        FlowScriptRef ref = FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.CONDITION, script, "ConditionBranchNode#script");
        branchNode.conditionScript = new ConditionScript(ref);
        return branchNode;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder extends BaseNodeBuilder<Builder, ConditionBranchNode> {

        public Builder() {
            super(ConditionBranchNode.defaultNode());
        }

        public Builder conditionScript(String script) {
            node.conditionScript = new ConditionScript(script);
            return this;
        }
    }
}
