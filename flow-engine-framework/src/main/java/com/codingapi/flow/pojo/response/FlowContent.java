package com.codingapi.flow.pojo.response;

import com.codingapi.flow.action.ActionType;
import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.permission.FormFieldPermission;
import com.codingapi.flow.manager.ActionManager;
import com.codingapi.flow.manager.NodeStrategyManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityPolicy;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.workflow.Workflow;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流程详情
 */
@Data
public class FlowContent {

    /**
     * 流程记录编号
     */
    private long recordId;

    /**
     * 流程id
     * 每一次流程启动时生成，直到流程结束
     */
    private String processId;

    /**
     * 流程编号
     */
    private String workId;

    /**
     * 流程设计名称
     */
    private String workTitle;

    /**
     * 流程设计备注
     */
    private String workDescription;

    /**
     * 流程创建时间
     */
    private long createTime;

    /**
     * 流程编码
     */
    private String workCode;
    /**
     * 流程视图
     */
    private String view;

    /**
     * 视图代码
     */
    private String code;

    /**
     * 视图标题
     */
    private String viewTitle;

    /**
     * 节点名称
     */
    private String nodeName;

    /**
     * 节点Id
     */
    private String nodeId;

    /**
     * 节点类型
     */
    private String nodeType;

    /**
     * 流程标题
     */
    private String title;

    /**
     * 审批意见是否必填
     */
    private boolean adviceRequired;

    /**
     * 签名是否必填
     */
    private boolean signRequired;

    /**
     * 是否隐藏审批意见，开启后审批时不展示审批意见输入框
     */
    private boolean adviceHidden;

    /**
     * 表单元数据
     */
    private FlowForm form;

    /**
     * 表单字段权限
     */
    private List<FormFieldPermission> fieldPermissions;
    /**
     * 流程记录
     */
    private List<Body> todos;

    /**
     * 展示流程按钮
     */
    private List<Map<String, Object>> actions;

    /**
     * 全部展示按钮
     */
    private List<Map<String, Object>> actionList;

    /**
     * 是否可合并
     */
    private boolean mergeable;

    /**
     * 流程发起者
     */
    private FlowOperator createOperator;

    /**
     * 当前审批者
     */
    private FlowOperator currentOperator;

    /**
     * 当前节点待审批人员（不含当前操作人）
     *
     * <p>减签等动作的目标必须来自当前节点实例，不能从宿主用户列表随意选取：合并审批
     * 场景下每个流程实例的待审批人集合可能不同，候选人按流程实例维度计算。
     */
    private List<FlowOperator> currentNodeOperators;

    /**
     * 流程状态 | 运行中、已完成、异常、删除
     */
    private int flowState;

    /**
     * 节点状态 | 待办、已办
     */
    private int recordState;

    /**
     * 历史记录
     */
    private List<History> histories;

    /**
     * 所有节点
     */
    private List<NodeOption> nodes;

    /**
     * 可退回节点。
     *
     * <p>只包含当前记录真实执行过的历史节点（剔除当前节点），并按“最近经过的节点”优先排序，
     * 供退回弹框直接渲染候选列表；为空表示当前记录没有可退回的节点（如开始节点）。
     * 与 {@link #nodes} 的全量流程定义节点区分，避免前端从定义节点中截取导致越界选择（issue #270）。</p>
     */
    private List<NodeOption> backNodes;

    /**
     * 支持撤销
     */
    private boolean revoke;

    /**
     * 支持催办
     */
    private boolean urge;

    /**
     * 支持子流程数据重置（独立能力标识，非审批动作）。
     * <p>当前待办记录位于已开启重置能力、且已汇聚完成的子流程下游时为 true；
     * 前端可据此标识自行决定交互呈现方式，调用 {@code /api/cmd/record/subProcess/reset} 接口。</p>
     */
    private boolean resetSubProcess;

    /**
     * 支持二次发起（独立能力标识，非审批动作）。
     * <p>仅当当前记录已正常完成且操作人为流程管理员时为 true；前端可据此在已办详情中
     * 展示「重新发起」入口，调用 {@code /api/cmd/record/reissue} 接口。</p>
     */
    private boolean reissue;

    /**
     * 设置操作动作按钮
     *
     */
    public void setOperationAction(Workflow workflow, FlowRecord flowRecord) {
        if (flowRecord == null) {
            this.revoke = false;
            this.urge = false;
        } else {
            if (flowRecord.isFinish()) {
                this.revoke = false;
                this.urge = false;
            }

            if (flowRecord.isTodo()) {
                this.revoke = false;
                this.urge = false;
            }

            // 自动办结记录（相同人员自动通过 / 或签并签遗留待办的自动已办）未发生真实审批，
            // 不暴露撤销/催办入口，与服务端 FlowRevokeService 的 isAutoDone 拦截保持一致（issue #226）
            if (flowRecord.isDone() && !flowRecord.isFinish() && !flowRecord.isAutoDone()) {
                IFlowNode node = workflow.getFlowNode(flowRecord.getNodeId());
                this.revoke = node.strategyManager().isEnableRevoke();
                this.urge = workflow.strategyManager().isEnableUrge();
            }
        }
    }

    public void pushCurrentNode(FlowSession flowSession) {
        IFlowNode currentNode = flowSession.getCurrentNode();
        if (currentNode != null) {
            ActionManager actionManager = currentNode.actionManager();
            NodeStrategyManager strategyManager = currentNode.strategyManager();
            this.actions = filterUnsupportedActions(toActionMaps(actionManager.filterActions(flowSession)));
            this.actionList = toActionMaps(actionManager.getActions());
            this.adviceRequired = strategyManager.isAdviceRequired();
            this.signRequired = strategyManager.isSignRequired();
            this.adviceHidden = strategyManager.isAdviceHidden();
            this.nodeId = currentNode.getId();
            this.nodeName = currentNode.getName();
            this.currentNodeOperators = loadCurrentNodeOperators(flowSession);
            this.nodeType = currentNode.getType();
            this.fieldPermissions = strategyManager.getFieldPermissions();
            Map<String, Object> nodeData = currentNode.toMap();
            this.view = (String) nodeData.get("view");
            this.code = (String) nodeData.get("code");
            this.viewTitle = (String) nodeData.get("viewTitle");
        }
    }

    /**
     * 过滤当前不可执行的按钮。
     *
     * <p>没有任何可退回节点时（开始节点或流程首个节点），退回动作不应出现在展示按钮集合中，
     * 否则会出现“按钮可点但提交必然失败”的错误交互（issue #270）。
     * {@link #actionList} 仍保留节点配置的全部按钮，前端按展示集合自行隐藏。</p>
     *
     * @param actions 节点过滤后的展示动作
     * @return 过滤后的展示动作
     */
    private List<Map<String, Object>> filterUnsupportedActions(List<Map<String, Object>> actions) {
        if (this.backNodes != null && !this.backNodes.isEmpty()) {
            return actions;
        }
        return actions.stream()
                .filter(action -> !ActionType.RETURN.name().equals(action.get("type")))
                .toList();
    }

    /**
     * 输出动作配置，并附加运行期能力标记。
     *
     * <p>{@code batchable} 表示该动作是否支持合并批量提交，由 {@link IFlowAction#batchable()} 声明。
     * 该标记只在响应中附加，不写入动作的持久化配置（{@link IFlowAction#toMap()}）。
     */
    private static List<Map<String, Object>> toActionMaps(List<IFlowAction> actions) {
        return actions.stream().map(action -> {
            Map<String, Object> data = new HashMap<>(action.toMap());
            data.put("batchable", action.batchable());
            return data;
        }).toList();
    }

    /**
     * 计算当前节点实例中的待审批人员（按人去重，排除当前操作人）。
     *
     * <p>口径与减签目标解析一致：仅取仍待审批的记录（含顺序审批中尚未激活的隐藏记录），
     * 且只取同一流程实例的数据，避免仓储按 {@code (fromId, nodeId)} 查询时混入其他流程实例。
     *
     * <p>合并审批是多条流程实例的待办聚合展示，各自的待审批人集合可能不同，
     * 因此候选人员只能按单条流程记录计算，不能跨流程合并。
     */
    private List<FlowOperator> loadCurrentNodeOperators(FlowSession flowSession) {
        FlowRecord currentRecord = flowSession.getCurrentRecord();
        List<FlowRecord> currentNodeRecords = flowSession.getCurrentNodeRecords();
        if (currentRecord == null || currentNodeRecords == null) {
            return List.of();
        }
        return resolveCurrentNodeOperators(currentRecord, currentNodeRecords);
    }

    /**
     * 计算当前节点实例中的待审批人员（按参与人去重，排除当前操作人）。
     *
     * <p>去重口径由身份匹配策略决定（issue #297）：{@code STRICT} 下参与人由
     * {@code (人员id, 身份)} 共同标识（issue #288 衍生 / #290）；{@code USER_ONLY} 下同一个人
     * 只算一个参与人。
     *
     * @param currentRecord      当前流程记录（用于取当前操作人与其身份）
     * @param currentNodeRecords 当前节点的流程记录
     * @return 待审批人员列表（保持记录顺序）
     */
    static List<FlowOperator> resolveCurrentNodeOperators(FlowRecord currentRecord, List<FlowRecord> currentNodeRecords) {
        Map<String, FlowOperator> operators = new LinkedHashMap<>();
        for (FlowRecord record : currentNodeRecords) {
            if (record == null || !currentRecord.getProcessId().equals(record.getProcessId())) {
                continue;
            }
            if (!record.isPendingApproval()) {
                continue;
            }
            // 排除当前操作人时按身份匹配策略判断（issue #297）：USER_ONLY 下同一人换身份仍视为本人
            if (OperatorIdentityPolicy.matches(currentRecord.getCurrentOperatorId(),
                    currentRecord.getCurrentOperatorIdentity(),
                    record.getCurrentOperatorId(), record.getCurrentOperatorIdentity())) {
                continue;
            }
            // USER_ONLY 下同一个人只展示一次；STRICT 下按 (人员id, 身份) 区分
            String operatorKey = OperatorIdentityPolicy.matchMode() == OperatorIdentityMatchMode.USER_ONLY
                    ? String.valueOf(record.getCurrentOperatorId())
                    : record.getCurrentOperatorId() + OperatorIdentity.KEY_SEPARATOR
                    + OperatorIdentity.normalize(record.getCurrentOperatorIdentity());
            operators.putIfAbsent(operatorKey,
                    new FlowOperator(record.getCurrentOperatorId(), record.getCurrentOperatorName(),
                            record.getCurrentOperatorIdentity()));
        }
        return List.copyOf(operators.values());
    }

    public void pushWorkflow(Workflow workflow) {
        this.form = workflow.getForm();
        this.workCode = workflow.getCode();
        this.workId = workflow.getId();
        this.workTitle = workflow.getTitle();
        this.workDescription = workflow.getDescription();
        this.nodes = workflow.getNodes().stream().map(NodeOption::new).toList();
    }

    public void pushRecords(FlowRecord record, List<FlowRecord> mergeRecords) {
        this.recordId = record.getId();
        this.processId = record.getProcessId();
        this.createOperator = new FlowOperator(record.getCreateOperatorId(), record.getCreateOperatorName(),
                record.getCreateOperatorIdentity());
        this.mergeable = record.isTodo() && record.isMergeable();
        this.flowState = record.getFlowState();
        this.recordState = record.getRecordState();
        this.title = record.getTitle();
        this.createTime = record.getCreateTime();

        this.todos = new ArrayList<>();
        for (FlowRecord item : mergeRecords) {
            Body body = new Body();
            body.setRecordId(item.getId());
            body.setProcessId(item.getProcessId());
            body.setWorkTitle(item.getWorkTitle());
            body.setNodeId(item.getNodeId());
            body.setNodeName(item.getNodeName());
            body.setNodeType(item.getNodeType());
            body.setSubmitOperator(new FlowOperator(item.getSubmitOperatorId(), item.getSubmitOperatorName(),
                    item.getSubmitOperatorIdentity()));
            body.setCreatedOperator(new FlowOperator(item.getCreateOperatorId(), item.getCreateOperatorName(),
                    item.getCreateOperatorIdentity()));
            body.setTitle(item.getTitle());
            body.setData(item.getFormData());
            body.setRecordState(item.getRecordState());
            body.setFlowState(item.getFlowState());
            body.setCreateTime(item.getCreateTime());
            this.todos.add(body);
        }
    }

    public void pushHistory(Workflow workflow, List<FlowRecord> historyRecords) {
        this.histories = new ArrayList<>();
        for (FlowRecord item : historyRecords) {
            IFlowNode node = workflow.getFlowNode(item.getNodeId());
            History history = new History();
            history.setRecordId(item.getId());
            history.setTitle(item.getTitle());
            history.setAdvice(item.getAdvice());
            history.setSignKey(item.getSignKey());
            history.setNodeName(node.getName());
            history.setNodeId(item.getNodeId());
            history.setNodeType(item.getNodeType());
            history.setUpdateTime(item.getUpdateTime());
            history.setCurrentOperator(new FlowOperator(item.getCurrentOperatorId(), item.getCurrentOperatorName(),
                    item.getCurrentOperatorIdentity()));
            this.histories.add(history);
        }
    }

    public void pushCurrentOperator(IFlowOperator currentOperator) {
        this.currentOperator = new FlowOperator(currentOperator);
        this.createOperator = new FlowOperator(currentOperator);
    }

    @Data
    public static class History {
        /**
         * 流程编号
         */
        private long recordId;
        /**
         * 流程标题
         */
        private String title;

        /**
         * 审批意见
         */
        private String advice;

        /**
         * 签名key
         */
        private String signKey;

        /**
         * 节点名称
         */
        private String nodeName;

        /**
         * 节点id
         */
        private String nodeId;
        /**
         * 节点类型
         */
        private String nodeType;

        /**
         * 更新时间
         */
        private long updateTime;

        /**
         * 当前审批人
         */
        private FlowOperator currentOperator;
    }

    @Data
    public static class Body {
        /**
         * 流程记录编号
         */
        private long recordId;

        /**
         * 流程id
         * 每一次流程启动时生成，直到流程结束
         */
        private String processId;

        /**
         * 流程设计名称
         */
        private String workTitle;

        /**
         * 节点Id
         */
        private String nodeId;

        /**
         * 节点名称
         */
        private String nodeName;

        /**
         * 节点类型
         */
        private String nodeType;
        /**
         * 流程标题
         */
        private String title;

        /**
         * 流程提交人
         */
        private FlowOperator submitOperator;

        /**
         * 流程创建者
         */
        private FlowOperator createdOperator;

        /**
         * 流程创建时间
         */
        private long createTime;

        /**
         * 表单数据
         */
        private Map<String, Object> data;

        /**
         * 节点状态 | 待办、已办
         */
        private int recordState;
        /**
         * 流程状态 | 运行中、已完成、异常、删除
         */
        private int flowState;
    }
}
