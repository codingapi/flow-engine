package com.codingapi.flow.workflow;

import com.alibaba.fastjson.JSON;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.manager.FlowNodeManager;
import com.codingapi.flow.manager.WorkflowStrategyManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.factory.NodeFactory;
import com.codingapi.flow.node.helper.BackNodeHelper;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.script.node.OperatorMatchScript;
import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.request.GroovyWorkflowRequest;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.workflow.IWorkflowStrategy;
import com.codingapi.flow.strategy.workflow.InterfereStrategy;
import com.codingapi.flow.strategy.workflow.UrgeStrategy;
import com.codingapi.flow.strategy.workflow.WorkflowStrategyFactory;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 流程对象
 */
@Getter
@AllArgsConstructor
public class Workflow {

    /**
     * 流程id
     */
    private String id;
    /**
     * 流程编号
     */
    private String code;
    /**
     * 流程名称
     */
    private String title;

    /**
     * 流程描述
     */
    private String description;

    /**
     * 创建者
     */
    private IFlowOperator createdOperator;

    /**
     * 创建时间
     */
    private long createdTime;

    /**
     * 更新时间
     */
    private long updatedTime;

    /**
     * 流程表单
     */
    private FlowForm form;

    /**
     * 创建者脚本
     */
    private OperatorMatchScript operatorCreateScript;

    /**
     * 流程节点
     */
    private List<IFlowNode> nodes;

    /**
     * 流程策略
     */
    private List<IWorkflowStrategy> strategies;


    /**
     * 启用状态
     */
    private boolean enable;

    /**
     * 最大子流程嵌套深度。
     * <p>运行期创建子流程时沿 parentId 父链统计嵌套层数，超过该值将拒绝创建，
     * 用于兜底防护"子流程创建自身/祖先流程"等循环配置导致的无限递归。
     */
    private int maxNestDepth;

    /**
     * 默认最大子流程嵌套深度。
     */
    public static final int DEFAULT_MAX_NEST_DEPTH = 10;


    public boolean isDisable() {
        return !enable;
    }

    protected Workflow() {
        this.id = FlowIDGeneratorGatewayContext.getInstance().generateWorkId();
        this.code = FlowIDGeneratorGatewayContext.getInstance().generateWorkCode();
        this.createdTime = System.currentTimeMillis();
        this.operatorCreateScript = OperatorMatchScript.any();
        this.nodes = new ArrayList<>();
        this.strategies = defaultStrategies();
        this.enable = false;
        this.maxNestDepth = DEFAULT_MAX_NEST_DEPTH;
        this.updateTime();
    }

    public void addDefaultNodesAndEdges() {
        this.nodes.addAll(defaultNodes());
    }

    private List<IFlowNode> defaultNodes() {
        List<IFlowNode> nodeList = new ArrayList<>();
        nodeList.add(StartNode.defaultNode());
        nodeList.add(EndNode.defaultNode());
        return nodeList;
    }


    private List<IWorkflowStrategy> defaultStrategies() {
        List<IWorkflowStrategy> strategyList = new ArrayList<>();
        strategyList.add(InterfereStrategy.defaultStrategy());
        strategyList.add(UrgeStrategy.defaultStrategy());
        return strategyList;
    }


    protected void setId(String id) {
        this.id = id;
    }

    protected void setCode(String code) {
        this.code = code;
    }

    protected void setTitle(String title) {
        this.title = title;
    }

    protected void setDescription(String description) {
        this.description = description;
    }

    protected void setCreatedOperator(IFlowOperator createdOperator) {
        this.createdOperator = createdOperator;
    }

    protected void setForm(FlowForm form) {
        this.form = form;
    }

    protected void setOperatorCreateScript(OperatorMatchScript operatorCreateScript) {
        this.operatorCreateScript = operatorCreateScript;
    }

    protected void setNodes(List<IFlowNode> nodes) {
        this.nodes = nodes;
    }

    protected void setCreatedTime(long createdTime) {
        this.createdTime = createdTime;
    }

    protected void setUpdatedTime(long updatedTime) {
        this.updatedTime = updatedTime;
    }

    protected void setStrategies(List<IWorkflowStrategy> strategies) {
        this.strategies = strategies;
    }

    protected void setMaxNestDepth(int maxNestDepth) {
        this.maxNestDepth = maxNestDepth;
    }


    /**
     * 转换为json
     *
     * @return json
     */
    public String toJson() {
        Map<String, Object> map = new HashMap<>();
        map.put("id", id);
        map.put("code", code);
        map.put("title", title);
        map.put("description", description);
        if (createdOperator != null) {
            map.put("createdOperator", String.valueOf(createdOperator.getUserId()));
        }
        if (form != null) {
            map.put("form", form.toMap());
        }
        map.put("operatorCreateScript", FlowScriptJsonContext.getInstance().toJsonValue(
                operatorCreateScript != null ? operatorCreateScript.getScript() : null,
                "Workflow#operatorCreateScript"));
        // 不能使用 Stream#toList：空流返回共享的不可变空列表单例，Fastjson 会为
        // 多个空集合输出 $ref（issue #339）。每个槽位必须是独立集合。
        map.put("nodes", new ArrayList<>(nodes.stream().map(IFlowNode::toMap).toList()));
        map.put("createdTime", String.valueOf(createdTime));
        map.put("updatedTime", String.valueOf(updatedTime));
        map.put("strategies", new ArrayList<>(strategies.stream().map(IWorkflowStrategy::toMap).toList()));
        map.put("maxNestDepth", maxNestDepth);
        return JSON.toJSONString(map);
    }

    /**
     * 转换为设计器 JSON：脚本槽位输出 {@code {key, content}}，其余结构与 {@link #toJson()} 一致。
     * <p>
     * 持久化（{@link #toJson()}）只写 key；设计器加载、新建流程/节点、导入导出需要正文时用本方法。
     *
     * @return 设计器 JSON
     */
    public String toDesignJson() {
        return FlowScriptJsonContext.getInstance().withRef(this::toJson);
    }


    public static Workflow formJson(String json) {
        return FlowScriptJsonContext.getInstance().withContents(null, () -> formJsonInternal(json));
    }

    /**
     * 解析工作流 JSON，并用指定的 key → content 表补齐脚本正文（导入、运行时快照）。
     *
     * @param json     工作流 JSON
     * @param contents key → content，可为 null
     * @return 工作流对象
     */
    public static Workflow formJson(String json, Map<String, String> contents) {
        return FlowScriptJsonContext.getInstance().withContents(contents, () -> formJsonInternal(json));
    }

    @SuppressWarnings("unchecked")
    private static Workflow formJsonInternal(String json) {
        Map<String, Object> data = JSON.parseObject(json);

        Workflow workflow = new Workflow();
        workflow.setId((String) data.get("id"));
        workflow.setCode((String) data.get("code"));
        workflow.setDescription((String) data.get("description"));
        workflow.setTitle((String) data.get("title"));
        workflow.setCreatedTime(Long.parseLong((String) data.get("createdTime")));
        workflow.setUpdatedTime(Long.parseLong((String) data.get("updatedTime")));
        // toJson() 在创建人为空时不输出 createdOperator，这里必须同样允许缺失，
        // 否则无创建人的流程无法完成 JSON 往返（issue #331 版本复制用例）。
        Object createdOperator = data.get("createdOperator");
        if (createdOperator != null) {
            workflow.setCreatedOperator(GatewayContext.getInstance()
                    .getFlowOperator(Long.parseLong(createdOperator.toString())));
        }
        workflow.setForm(FlowForm.fromMap((Map<String, Object>) data.get("form")));
        FlowScriptRef operatorCreateScript = FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.OPERATOR_MATCH, data.get("operatorCreateScript"),
                        "Workflow#operatorCreateScript");
        workflow.setOperatorCreateScript(new OperatorMatchScript(operatorCreateScript));

        List<Map<String, Object>> nodes = (List<Map<String, Object>>) data.get("nodes");
        if (nodes != null) {
            List<IFlowNode> nodeList = new ArrayList<>();
            for (Map<String, Object> node : nodes) {
                IFlowNode flowNode = NodeFactory.getInstance().createNode(node);
                nodeList.add(flowNode);
            }
            workflow.setNodes(nodeList);
        }

        List<Map<String, Object>> strategies = (List<Map<String, Object>>) data.get("strategies");
        if (strategies != null) {
            List<IWorkflowStrategy> strategyList = new ArrayList<>();
            for (Map<String, Object> item : strategies) {
                IWorkflowStrategy strategy = WorkflowStrategyFactory.getInstance().createStrategy(item);
                strategyList.add(strategy);
            }
            workflow.setStrategies(strategyList);
        }

        Object maxNestDepth = data.get("maxNestDepth");
        workflow.setMaxNestDepth(maxNestDepth == null
                ? DEFAULT_MAX_NEST_DEPTH
                : Integer.parseInt(maxNestDepth.toString()));

        return workflow;
    }

    public WorkflowStrategyManager strategyManager() {
        return new WorkflowStrategyManager(strategies);
    }


    /**
     * 匹配创建者
     *
     * @param flowOperator 创建者
     * @return 是否匹配
     */
    public boolean matchCreatedOperator(IFlowOperator flowOperator) {
        GroovyWorkflowRequest request = new GroovyWorkflowRequest(flowOperator, this);
        return operatorCreateScript.execute(request);
    }

    /**
     * 验证流程
     */
    public void verify() {
        this.verifyFields();
        this.verifyNodes();
    }


    /**
     * 启动流程
     */
    public void enable() {
        this.verify();
        this.enable = true;
        this.updateTime();
    }


    /**
     * 禁用流程
     */
    public void disable() {
        this.enable = false;
        this.updateTime();
    }


    private void verifyFields() {
        if (!StringUtils.hasText(id)) {
            throw FlowValidationException.required("workflow id");
        }
        if (!StringUtils.hasText(code)) {
            throw FlowValidationException.workflowRequired("code");
        }
        if (!StringUtils.hasText(title)) {
            throw FlowValidationException.workflowRequired("title");
        }
        if (createdTime <= 0) {
            throw FlowValidationException.workflowRequired("createdTime");
        }
        if (form == null) {
            throw FlowValidationException.workflowRequired("form");
        }
        if (createdOperator == null) {
            throw FlowValidationException.workflowRequired("createdOperator");
        }
        if (nodes == null || nodes.isEmpty()) {
            throw FlowValidationException.workflowRequired("nodes");
        }
    }


    /**
     * 获取可以回退的节点列表
     */
    public List<IFlowNode> getNackNodes(IFlowNode node) {
        BackNodeHelper backNodeHelper = new BackNodeHelper(this, node);
        return backNodeHelper.getBackNodes();
    }


    private void verifyNodes() {
        int start = 0;
        int end = 0;
        for (IFlowNode node : nodes) {
            if (node instanceof StartNode) {
                start++;
            }
            if (node instanceof EndNode) {
                end++;
            }
        }
        if (start != 1 || end != 1) {
            if (start != 1) {
                throw FlowValidationException.nodeRequired("startNode");
            } else {
                throw FlowValidationException.nodeRequired("endNode");
            }
        }

        verifyNodeIds();
        for (IFlowNode node : nodes) {
            node.verifyNode(form);
        }
    }

    /**
     * 校验节点 id 非空且全流程唯一（含 blocks 内嵌子节点）。
     * <p>
     * 接口层/导入数据可能绕过设计器写入重复 id；重复 id 会让路由与记录关联
     * 指向不确定的节点（issue #336），因此必须在保存前阻断。
     */
    public void verifyNodeIds() {
        if (nodes == null) {
            return;
        }
        Set<String> ids = new HashSet<>();
        // blocks 中允许同一节点实例被多个分支共享（分支汇聚），按对象身份去重；
        // 只有「不同对象使用相同 id」才是接口层需要阻断的重复（issue #336）。
        Set<IFlowNode> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (IFlowNode node : nodes) {
            verifyNodeId(node, ids, visited);
        }
    }

    private void verifyNodeId(IFlowNode node, Set<String> ids, Set<IFlowNode> visited) {
        if (node == null || !visited.add(node)) {
            return;
        }
        if (!StringUtils.hasText(node.getId())) {
            throw FlowValidationException.nodeIdRequired();
        }
        if (!ids.add(node.getId())) {
            throw FlowValidationException.nodeIdDuplicated(node.getId());
        }
        List<IFlowNode> blocks = node.blocks();
        if (blocks != null) {
            for (IFlowNode block : blocks) {
                verifyNodeId(block, ids, visited);
            }
        }
    }

    public List<IFlowNode> nextNodes(IFlowNode node) {
        FlowNodeManager flowNodeManager = new FlowNodeManager(nodes);
        return flowNodeManager.getNextNodes(node);
    }

    public IFlowNode getFlowNode(String nodeId) {
        FlowNodeManager nodeManager = new FlowNodeManager(nodes);
        return nodeManager.getFlowNode(nodeId);
    }

    public IFlowNode getStartNode() {
        return nodes.stream().filter(node -> node instanceof StartNode)
                .findFirst().orElse(null);
    }

    public IFlowNode getEndNode() {
        return nodes.stream().filter(node -> node instanceof EndNode)
                .findFirst().orElse(null);
    }

    /**
     * 判断是否是后续的节点
     *
     * @param currentNode 当前节点
     * @param nextNode    退回节点
     * @return 是否是后续的节点
     */
    public boolean isNextNode(IFlowNode currentNode, IFlowNode nextNode) {
        List<IFlowNode> nextNodes = nextNodes(currentNode);
        for (IFlowNode node : nextNodes) {
            if (node.equals(nextNode)) {
                return true;
            } else {
                if (this.isNextNode(node, nextNode)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void updateTime() {
        this.updatedTime = System.currentTimeMillis();
    }

    public void resetWorkflow(IFlowOperator createdOperator) {
        this.id = FlowIDGeneratorGatewayContext.getInstance().generateWorkId();
        this.code = FlowIDGeneratorGatewayContext.getInstance().generateWorkCode();
        this.createdTime = System.currentTimeMillis();
        this.createdOperator = createdOperator;
        this.updateTime();
    }

    public void filterPermissions() {
        FlowForm meta = this.form;

        for (IFlowNode node : this.nodes) {
            FormFieldPermissionStrategy formFieldPermissionStrategy = node.strategyManager().getStrategy(FormFieldPermissionStrategy.class);
            if (formFieldPermissionStrategy != null) {
                formFieldPermissionStrategy.filterPermissions(meta);
            }
        }

    }
}
