package com.codingapi.flow.strategy.node;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;

import com.codingapi.flow.common.IMapConvertor;
import com.codingapi.flow.script.node.NodeTitleScript;
import com.codingapi.flow.session.FlowSession;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 节点标题策略配置
 */
@NoArgsConstructor
public class NodeTitleStrategy extends BaseStrategy {

    /**
     * 审批人配置脚本
     */
    @Getter
    private NodeTitleScript nodeTitleScript;

    public NodeTitleStrategy(String titleScript) {
        this.nodeTitleScript = new NodeTitleScript(titleScript);
    }


    @Override
    public void copy(INodeStrategy target) {
        this.nodeTitleScript = ((NodeTitleStrategy) target).nodeTitleScript;
    }

    public String generateTitle(FlowSession flowSession) {
        return nodeTitleScript.execute(flowSession);
    }

    public static NodeTitleStrategy defaultStrategy() {
        NodeTitleStrategy strategy = new NodeTitleStrategy();
        strategy.nodeTitleScript = NodeTitleScript.defaultScript();
        return strategy;
    }


    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = super.toMap();
        map.put("script", FlowScriptJsonContext.getInstance().toJsonValue(
                nodeTitleScript.getScript(), "NodeTitleStrategy#script"));
        return map;
    }

    public static NodeTitleStrategy fromMap(Map<String, Object> map) {
        NodeTitleStrategy strategy = IMapConvertor.fromMap(map, NodeTitleStrategy.class);
        if (strategy == null) return null;
        strategy.nodeTitleScript = new NodeTitleScript(FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.NODE_TITLE, map.get("script"), "NodeTitleStrategy#script"));
        return strategy;
    }


}
