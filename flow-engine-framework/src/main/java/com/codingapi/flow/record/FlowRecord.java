package com.codingapi.flow.record;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.manager.NodeStrategyManager;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.NotifyNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityContext;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.FlowAdvice;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.strategy.node.RecordMergeStrategy;
import com.codingapi.flow.workflow.Workflow;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 流程流转记录数据模型
 */
@Getter
@Setter
@AllArgsConstructor
public class FlowRecord {

    // 待办、已办
    public static int SATE_RECORD_TODO = 0;
    public static int SATE_RECORD_DONE = 1;

    // 运行中、已完成、终止、异常、删除
    public static int SATE_FLOW_RUNNING = 0;
    public static int SATE_FLOW_DONE = 1;
    public static int SATE_FLOW_FINISH = 2;
    public static int SATE_FLOW_ERROR = 3;
    public static int SATE_FLOW_DELETE = 4;

    /**
     * 待办合并键中身份后缀的分隔符（issue #288）。
     * <p>仅在身份非空时追加，默认身份不使用，保证存量键格式不变。
     */

    /**
     * 记录id
     */
    @Setter
    private long id;
    /**
     * 工作id
     */
    private long workRuntimeId;

    /**
     * 流程名称
     */
    private String workTitle;
    /**
     * 流程编码
     */
    private String workCode;
    /**
     * 节点id
     */
    private String nodeId;
    /**
     * 节点类型
     */
    private String nodeType;

    /**
     * 节点名称
     */
    private String nodeName;

    /**
     * 来源id
     */
    private long fromId;
    /**
     * 父节点id（用于子流程中）
     */
    private long parentId;

    /**
     * 表单数据
     */
    private Map<String, Object> formData;
    /**
     * 消息标题
     */
    private String title;
    /**
     * 读取时间
     */
    private long readTime;
    /**
     * 流程惟一标识
     * 每一次流程启动时生成，直到流程结束
     */
    private String processId;

    /**
     * 流程动作
     */
    private String actionId;

    /**
     * 动作类型
     */
    private String actionType;

    /**
     * 动作名称
     */
    private String actionName;

    /**
     * 审批意见
     */
    private String advice;

    /**
     * 签名key
     */
    private String signKey;

    /**
     * 当前审批人Id
     */
    private long currentOperatorId;

    /**
     * 当前审批人名称
     */
    private String currentOperatorName;

    /**
     * 提交审批人Id
     */
    private long submitOperatorId;

    /**
     * 提交审批人名称
     */
    private String submitOperatorName;

    /**
     * 代替的审批人Id
     */
    private long forwardOperatorId;

    /**
     * 代替的审批人名称
     */
    private String forwardOperatorName;

    /**
     * 有那个节点退回的
     */
    @Setter
    private String returnNodeId;


    /**
     * 当前节点下的排序,用于多人审批时控制节点的执行顺序
     */
    private int nodeOrder;

    /**
     * 是否隐藏记录（用于多人审批时）
     */
    private boolean hidden;

    /**
     * 是否被撤销，撤销的数据不能当作待办记录
     */
    private boolean revoked;

    /**
     * 是否抄送
     */
    private boolean notify;

    /**
     * 节点状态 | 待办 0、已办 1
     */
    private int recordState;
    /**
     * 流程状态 | 运行中 0、终止 1 已完成 2、异常 3、删除 4
     */
    private int flowState;
    /**
     * 更新时间
     */
    private long updateTime;
    /**
     * 创建时间
     */
    private long createTime;

    /**
     * 完成时间
     */
    private long finishTime;
    /**
     * 是否已读
     */
    private boolean readable;
    /**
     * 发起者id
     */
    private long createOperatorId;
    /**
     * 发起者名称
     */
    private String createOperatorName;

    /**
     * 异常信息
     */
    private String errMessage;

    /**
     * 超时到期时间
     */
    private long timeoutTime;
    /**
     * 是否可合并
     * {@link FlowRecord#getTodoKey()}
     */
    private boolean mergeable;
    /**
     * 合并审批类型，决定 {@link FlowRecord#getTodoKey()} 的合并依据
     */
    private RecordMergeStrategy.MergeType mergeType = RecordMergeStrategy.MergeType.APPROVER;
    /**
     * 被干预的用户Id
     */
    private long interferedOperatorId;

    /**
     * 被干预的用户名称
     */
    private String interferedOperatorName;

    /**
     * 委托记录id
     */
    private long delegateId;

    /**
     * 并行id
     */
    private String parallelId;

    /**
     * 并行分支节点id
     */
    private String parallelBranchNodeId;

    /**
     * 并行分支数量
     */
    private int parallelBranchTotal;

    /**
     * 发起者身份标识（issue #288）
     * <p>框架不解释其语义，空串表示默认身份，与未启用多身份的历史数据完全一致。
     *
     * @see com.codingapi.flow.operator.OperatorIdentity
     */
    private String createOperatorIdentity;

    /**
     * 提交审批人身份标识（issue #288）
     */
    private String submitOperatorIdentity;

    /**
     * 当前审批人身份标识（issue #288）
     */
    private String currentOperatorIdentity;

    /**
     * 代替的审批人身份标识（issue #288）
     */
    private String forwardOperatorIdentity;

    /**
     * 被干预的用户身份标识（issue #288）
     */
    private String interferedOperatorIdentity;

    /**
     * 办理人Id（issue #306）
     * <p>记录被办结时，本次实际办理人的用户 id；暂存与抄送刷新不写入。
     */
    private long handleOperatorId;

    /**
     * 办理人名称（issue #306）
     */
    private String handleOperatorName;

    /**
     * 办理人身份标识（issue #306）
     * <p>本次办理时使用的身份，空串表示默认身份。与「待办归属身份」
     * {@link FlowRecord#currentOperatorIdentity} 互不覆盖：办结不改变待办归属，
     * 只额外留下「谁以什么身份办的」。
     */
    private String handleOperatorIdentity;

    /**
     * 数据合并的依据,当开启时值为固定值，否则为随机数据
     * <p>合并依据由 {@link RecordMergeStrategy.MergeType} 决定：
     * <ul>
     *     <li>APPROVER — 审批人合并，按 {@link FlowRecord#currentOperatorId}</li>
     *     <li>CREATOR — 发起人合并，按 {@link FlowRecord#createOperatorId}</li>
     *     <li>SUBMITTER — 提交人合并，按 {@link FlowRecord#submitOperatorId}</li>
     * </ul>
     * 相同依据字段 + {@link FlowRecord#workRuntimeId} + {@link FlowRecord#nodeId} 的数据合并到一条记录上。
     *
     * <p>合并键是否包含身份由 {@link OperatorIdentityContext} 的匹配模式决定（issue #295）：
     * <ul>
     *     <li>{@link OperatorIdentityMatchMode#USER_ONLY}（starter 默认）— 身份不参与合并，
     *     同一人的两个身份在同一节点视为**一个参与人**，只保留一条待办。这也是「身份不是权限、
     *     同人可任意身份办理」语义的必然结果，否则同一个人会在列表里出现两条同样的待办；</li>
     *     <li>{@link OperatorIdentityMatchMode#STRICT}（framework 默认）— 身份是独立参与人，
     *     键必须带上身份，否则两个身份的待办会被合并成一条。为避免破坏存量数据，采用**兼容追加**策略：
     *     默认身份（空）保持历史键格式 {@code {operatorId}-{workRuntimeId}-{nodeId}}，
     *     非空身份追加 {@code #identity} 后缀。</li>
     * </ul>
     *
     * <p>模式切换后存量待办的键仍为旧格式，合并组会一分为二，属预期行为：
     * 需要收拢时执行 {@code FlowTodoMigrateService} 重建待办快照即可。
     */
    public String getTodoKey() {
        if (!mergeable) {
            return String.valueOf(id);
        }
        // 「谁参与合并」是领域决策，留在这里；「键怎么拼」是键格式，交给 TodoMergeKey。
        OperatorKey mergeOperator = switch (mergeType) {
            case CREATOR -> OperatorKey.of(createOperatorId, createOperatorIdentity);
            case SUBMITTER -> OperatorKey.of(submitOperatorId, submitOperatorIdentity);
            default -> OperatorKey.of(currentOperatorId, currentOperatorIdentity);
        };
        return TodoMergeKey.of(mergeOperator, workRuntimeId, nodeId, OperatorIdentityContext.getInstance().matchMode()).value();
    }


    public FlowRecord(FlowSession flowSession, int nodeOrder) {
        IFlowAction action = flowSession.getCurrentAction();
        // 当前操作者
        IFlowOperator sourceOperator = flowSession.getCurrentOperator();

        // 判断是否需要处理转接人
        // 条件1: NotifyNode 抄送记录
        // 条件2: 首次创建 FlowRecord (session.getCurrentRecord() == null，等价于 fromId == 0)
        boolean isNotifyNode = flowSession.getCurrentNode() instanceof NotifyNode;
        boolean isFirstCreate = flowSession.getCurrentRecord() == null;

        IFlowOperator currentOperator;
        if (isNotifyNode || isFirstCreate) {
            // NotifyNode 或首次创建，不使用转接人
            currentOperator = sourceOperator;
        } else {
            // 其他审批流转场景，调用 forwardOperator(FlowSession)
            currentOperator = flowSession.loadFinalForwardOperator(sourceOperator);
        }
        this.id = FlowIDGeneratorGatewayContext.getInstance().generateRecordId();
        this.workCode = flowSession.getWorkCode();
        this.workRuntimeId = flowSession.getWorkflowRuntimeId();
        // 后续流转记录继承自定义 workTitle（issue #197）：当前记录存在标题时沿用，否则回落流程定义标题
        FlowRecord currentFlowRecord = flowSession.getCurrentRecord();
        this.workTitle = currentFlowRecord != null && StringUtils.hasText(currentFlowRecord.getWorkTitle())
                ? currentFlowRecord.getWorkTitle()
                : flowSession.getWorkflow().getTitle();
        this.nodeId = flowSession.getCurrentNodeId();
        this.nodeType = flowSession.getCurrentNodeType();
        this.nodeName = flowSession.getCurrentNodeName();
        this.formData = flowSession.getFormData().toMapData();
        this.nodeOrder = nodeOrder;
        this.processId = FlowIDGeneratorGatewayContext.getInstance().generateProcessId();
        this.createOperatorId = flowSession.getCreatedOperator().getUserId();
        this.createOperatorName = flowSession.getCreatedOperator().getName();
        this.createOperatorIdentity = OperatorIdentity.of(flowSession.getCreatedOperator()).value();
        // 身份字段统一以空串兜底，避免出现 null 与空串两种「默认身份」表达
        this.forwardOperatorIdentity = OperatorIdentity.DEFAULT.value();
        this.interferedOperatorIdentity = OperatorIdentity.DEFAULT.value();
        this.handleOperatorIdentity = OperatorIdentity.DEFAULT.value();
        // 是否转交之后的人来审批的判断
        if (currentOperator.equals(sourceOperator)) {
            this.forwardOperatorId = 0;
        } else {
            this.forwardOperatorId = sourceOperator.getUserId();
            this.forwardOperatorName = sourceOperator.getName();
            this.forwardOperatorIdentity = OperatorIdentity.of(sourceOperator).value();
        }
        this.recordState = SATE_RECORD_TODO;
        this.actionId = action.id();
        this.actionType = action.type();
        this.actionName = action.title();

        this.currentOperatorId = currentOperator.getUserId();
        this.currentOperatorName = currentOperator.getName();
        this.currentOperatorIdentity = OperatorIdentity.of(currentOperator).value();

        this.submitOperatorId = flowSession.getSubmitOperatorId();
        this.submitOperatorName = flowSession.getSubmitOperatorName();
        this.submitOperatorIdentity = OperatorIdentity.of(flowSession.getSubmitOperator()).value();

        this.advice = flowSession.getAdvice().getAdvice();
        this.signKey = flowSession.getAdvice().getSignKey();
        this.flowState = SATE_FLOW_RUNNING;
        this.createTime = System.currentTimeMillis();
        this.hidden = false;

        flowSession.getCurrentNode().fillNewRecord(flowSession.updateSession(currentOperator), this);
        this.extendsRecord(flowSession.getCurrentRecord());

        this.verify();
    }


    public void cleanAction(){
        this.actionId = null;
        this.actionType = null;
        this.actionName = null;
    }


    /**
     * 继承记录
     *
     * @param record 传递的记录
     */
    public void extendsRecord(FlowRecord record) {
        if (record != null) {
            this.parallelBranchNodeId = record.parallelBranchNodeId;
            this.parallelBranchTotal = record.parallelBranchTotal;
            this.parallelId = record.parallelId;
            this.fromId = record.id;
            this.processId = record.processId;
            this.delegateId = record.delegateId;
            this.parentId = record.getParentId();
        }
    }

    /**
     * 让新记录归属原记录所在的节点实例。
     *
     * <p>转办、委派等"在同一节点内替换办理人"的动作会新建记录，新记录必须：
     * <ul>
     *     <li>与同节点其他记录共享 {@code fromId}（节点实例的分组依据）；</li>
     *     <li>继承原记录的 {@code nodeOrder}（多人审批的顺序槽位，转办/委派不新增审批席位）。</li>
     * </ul>
     * 否则 {@code findCurrentNodeRecords(fromId, nodeId)} 只能查到新记录自身，
     * 多人审批的完成判定、遗留待办自动办结和下游取数都会基于残缺的分组执行（issue #239）。
     *
     * @param record 原节点记录
     */
    public void inheritNodeInstance(FlowRecord record) {
        this.fromId = record.getFromId();
        this.nodeOrder = record.getNodeOrder();
    }

    /**
     * 解析当前记录所属节点实例的分组 id（同节点记录共享的 {@code fromId}）。
     *
     * <p>历史上转办/委派产生的记录会把 {@code fromId} 指向同节点的原记录，
     * 这里沿 {@code fromId} 链向上归并到真正的前驱记录，确保升级前已在运行的流程
     * 仍能按同一节点实例归组（issue #239）。
     *
     * @param repositoryHolder 仓储持有者
     * @return 节点实例分组 id
     */
    public long resolveNodeInstanceFromId(IRepositoryHolder repositoryHolder) {
        return resolveNodeInstanceFromId(repositoryHolder, this.fromId, this.nodeId);
    }

    /**
     * 解析指定节点实例的分组 id。
     *
     * @param repositoryHolder 仓储持有者
     * @param fromId           记录来源 id
     * @param nodeId           节点 id
     * @return 节点实例分组 id
     */
    public static long resolveNodeInstanceFromId(IRepositoryHolder repositoryHolder,
                                                 long fromId,
                                                 String nodeId) {
        long instanceFromId = fromId;
        Set<Long> visited = new HashSet<>();
        while (instanceFromId > 0 && visited.add(instanceFromId)) {
            FlowRecord parent = repositoryHolder.getRecordById(instanceFromId);
            if (parent == null || !nodeId.equals(parent.getNodeId())) {
                break;
            }
            instanceFromId = parent.getFromId();
        }
        return instanceFromId;
    }

    /**
     * 当满足条件以后需要清空并行的记录数据
     */
    public void clearParallel() {
        this.parallelBranchNodeId = null;
        this.parallelBranchTotal = 0;
        this.parallelId = null;
    }


    /**
     * 并行分支节点
     *
     * @param parallelBranchNodeId 并行分支节点id
     * @param parallelBranchCount  并行分支数量
     */
    public void parallelBranchNode(String parallelBranchNodeId, int parallelBranchCount, String parallelId) {
        this.parallelBranchNodeId = parallelBranchNodeId;
        this.parallelBranchTotal = parallelBranchCount;
        this.parallelId = parallelId;
    }

    public void verify() {
        if (!StringUtils.hasText(workCode)) {
            throw FlowValidationException.required("workCode");
        }
        if (!StringUtils.hasText(nodeId)) {
            throw FlowValidationException.required("nodeId");
        }
        if (!StringUtils.hasText(title)) {
            throw FlowValidationException.required("title");
        }
        if (!StringUtils.hasText(processId)) {
            throw FlowValidationException.required("processId");
        }
        if (createTime <= 0) {
            throw FlowValidationException.required("createTime");
        }
        if (fromId < 0) {
            throw FlowValidationException.required("fromId");
        }
        if (formData == null) {
            throw FlowValidationException.required("formData");
        }
        if (createOperatorId <= 0) {
            throw FlowValidationException.required("createOperator");
        }
    }

    /**
     * 记录上「当前办理人」的参与人标识。
     *
     * <p>参与人由 {@code (人员id, 身份)} 共同标识（issue #288），凡是拿记录上的人做判断的地方，
     * 都应先取得该标识，而不是把两个字段拆开传。
     *
     * @return 当前办理人标识
     */
    public OperatorKey currentOperatorKey() {
        return OperatorKey.of(currentOperatorId, currentOperatorIdentity);
    }

    /**
     * 校验该记录只能由给定参与人操作，否则抛出 {@code operatorNotMatch}。
     *
     * <p>撤回 / 催办 / 删除 / 子流程重置四个入口共用这一条领域规则（issue #297）：
     * 身份是否参与判定由 {@link OperatorIdentityContext} 统一控制，
     * 各服务不再各自比较 {@code operatorId + identity}。
     *
     * @param operator 请求发起人标识
     */
    public void verifyOperator(OperatorKey operator) {
        if (!OperatorIdentityContext.getInstance().matches(operator, currentOperatorKey())) {
            throw FlowStateException.operatorNotMatch();
        }
    }

    /**
     * 是否异常
     */
    public boolean isError(){
        return StringUtils.hasText(this.errMessage);
    }

    /**
     * 判断是否待办
     *
     * @return true/false
     */
    public boolean isTodo() {
        return recordState == SATE_RECORD_TODO && flowState == SATE_FLOW_RUNNING && !hidden && !revoked;
    }

    /**
     *  是否已办
     */
    public boolean isDone() {
        return recordState == SATE_RECORD_DONE && !hidden && !revoked;
    }

    /**
     * 是否仍待审批。
     *
     * <p>与 {@link #isTodo()} 的区别是不排除隐藏记录：顺序审批中尚未激活后续审批人的记录
     * 虽然当前不可见，但仍属于该节点的待办队列，后续会按序号激活为待办。
     * 减签目标解析、加签重复校验、节点待审批人统计都以该口径为准。
     */
    public boolean isPendingApproval() {
        return recordState == SATE_RECORD_TODO && flowState == SATE_FLOW_RUNNING && !revoked;
    }


    /**
     * 判断是否已完成
     */
    public boolean isFinish() {
        return flowState != SATE_FLOW_RUNNING;
    }

    /**
     * 判断节点类型
     *
     * @param nodeType 节点类型
     * @return true/false
     */
    public boolean isNodeType(String nodeType) {
        return this.nodeType.equals(nodeType);
    }

    /**
     * 更新记录
     *
     * @param flowSession 流程会话
     * @param pass        是否通过
     */
    public void update(FlowSession flowSession, boolean pass) {
        IFlowAction flowAction = flowSession.getCurrentAction();
        FlowAdvice flowAdvice = flowSession.getAdvice();
        this.formData = flowSession.getFormData().toMapData();
        this.actionId = flowAction.id();
        this.actionType = flowAction.type();
        this.actionName = flowAction.title();
        this.readable = true;
        this.readTime = System.currentTimeMillis();
        this.updateTime = System.currentTimeMillis();
        this.recordState = pass ? SATE_RECORD_DONE : SATE_RECORD_TODO;

        // 设置流程干预人信息，流程干预只能由流程管理员才能操作。
        // 是否属于「他人代办」由身份匹配策略决定（issue #297）：USER_ONLY 下同一人换身份办理不算干预，
        // STRICT 下仍按 (userId, identity) 判定（issue #288）。
        OperatorKey currentOperator = flowSession.getCurrentOperator() == null
                ? null : OperatorKey.of(flowSession.getCurrentOperator());
        if (!OperatorIdentityContext.getInstance().matches(currentOperator, currentOperatorKey())) {
            this.interferedOperatorId = flowSession.getCurrentOperator().getUserId();
            this.interferedOperatorName = flowSession.getCurrentOperator().getName();
            this.interferedOperatorIdentity = OperatorIdentity.of(flowSession.getCurrentOperator()).value();
        }

        if (flowAdvice != null) {
            this.advice = flowAdvice.getAdvice();
            this.signKey = flowAdvice.getSignKey();
        }
    }

    /**
     * 记录本次办理人（issue #306）。
     *
     * <p>必须由「真正办结」的动作显式调用（通过 / 拒绝 / 退回 / 转办 / 委派）。
     * 暂存（{@link com.codingapi.flow.action.actions.SaveAction}）与抄送刷新
     * （{@link #notifyRecord(com.codingapi.flow.session.FlowSession)}）只是刷新记录内容、
     * 并未产生办理结果，因此不能写入，否则会把暂存人、抄送接收人误记为办理人。
     *
     * <p>不修改 {@link #currentOperatorId} / {@link #currentOperatorIdentity}：
     * 待办归属身份在办结后仍需保留（见 docs/Integration/operator-identity.md §4.4）。
     *
     * @param operator 本次实际办理人
     */
    public void markHandleOperator(IFlowOperator operator) {
        if (operator == null) {
            return;
        }
        this.handleOperatorId = operator.getUserId();
        this.handleOperatorName = operator.getName();
        this.handleOperatorIdentity = OperatorIdentity.of(operator).value();
    }

    public void clearNotify(){
        this.readable = false;
        this.readTime = 0;
        this.advice = null;
        this.signKey = null;
        this.notify = true;
        this.forwardOperatorId = 0;
        // 转交身份必须同步清零，否则身份会残留在记录上，被后续复用带出错误的参与人身份（issue #288 衍生 / #294）
        this.forwardOperatorIdentity = OperatorIdentity.DEFAULT.value();
    }


    /**
     * 清空已办
     */
    public void clearDone() {
        this.readable = true;
        this.readTime = System.currentTimeMillis();
        this.updateTime = System.currentTimeMillis();
        this.recordState = SATE_RECORD_TODO;
        this.advice = null;
        this.signKey = null;
    }


    /**
     * 多人审批（或签/并签）场景下，节点完成后同节点其他未办理的待办记录自动置为已办（已审核）。
     * <p>仅更新记录状态与时间，不记录动作信息，也不视为流程干预。
     * 自动办结未发生实际审批动作，需同步清空继承的审批意见与签名，避免展示上一审批人的签名。
     */
    public void autoDone() {
        this.readable = true;
        this.readTime = System.currentTimeMillis();
        this.updateTime = System.currentTimeMillis();
        this.recordState = SATE_RECORD_DONE;
        this.advice = null;
        this.signKey = null;
    }

    /**
     * 是否自动跳过的记录。
     * <p>多人审批（或签/并签）场景下，节点完成后同节点其他候选人的待办被自动置为已办，
     * 未发生实际审批动作（无审批动作信息）。真实审批的记录 {@code update()} 会写入 actionId，
     * 自动跳过的记录保持新建时的 actionId 为空，据此区分。
     *
     * @return true 表示该记录为自动跳过（未实际审批）；false 表示待办或已实际审批
     */
    public boolean isAutoDone() {
        return recordState == SATE_RECORD_DONE && actionId == null;
    }


    /**
     * 流程结束
     */
    public void finish(boolean success) {
        this.flowState = success ? SATE_FLOW_FINISH : SATE_FLOW_DONE;
        this.finishTime = System.currentTimeMillis();
    }


    /**
     * 抄送记录更新
     */
    public void notifyRecord(FlowSession flowSession) {
        IFlowNode currentNode = flowSession.getCurrentNode();
        NodeStrategyManager nodeStrategyManager = currentNode.strategyManager();
        this.setTitle(nodeStrategyManager.generateTitle(flowSession));
        this.setTimeoutTime(nodeStrategyManager.getTimeoutTime());
        this.setMergeable(nodeStrategyManager.isEnableMergeable());
        this.setMergeType(nodeStrategyManager.getMergeType());
        this.update(flowSession, true);
        this.clearNotify();
    }


    public void hidden() {
        this.hidden = true;
    }

    public void show() {
        this.hidden = false;
    }

    public boolean isShow() {
        return !hidden;
    }


    /**
     * 判断是否退回
     */
    public boolean isReturnRecord() {
        return StringUtils.hasText(returnNodeId);
    }

    public void resetNodeOrder(int nodeOrder) {
        this.nodeOrder = nodeOrder;
    }

    /**
     * 转换为FlowAdvice
     *
     * @param workflow 流程设计器
     * @return FlowAdvice
     */
    public FlowAdvice toAdvice(Workflow workflow) {
        FlowAdvice flowAdvice = new FlowAdvice(advice);
        flowAdvice.setSignKey(signKey);
        IFlowNode flowNode = workflow.getFlowNode(nodeId);
        IFlowAction flowAction = flowNode.actionManager().getActionById(actionId);
        flowAdvice.setAction(flowAction);
        return flowAdvice;
    }

    /**
     * 重置加签节点信息，并同步写入被加签人的账号、姓名、身份（issue #354）。
     */
    public void resetAddAudit(long fromId, int nodeOrder, IFlowOperator currentOperator, boolean hidden) {
        this.fromId = fromId;
        this.nodeOrder = nodeOrder;
        this.currentOperatorId = currentOperator.getUserId();
        this.currentOperatorName = currentOperator.getName();
        this.currentOperatorIdentity = OperatorIdentity.of(currentOperator).value();
        this.hidden = hidden;
    }

    public FlowRecord create(FlowSession flowSession) {
        FlowRecord flowRecord = new FlowRecord(flowSession, 0);
        flowRecord.currentOperatorId = flowSession.getCurrentOperator().getUserId();
        flowRecord.currentOperatorName = flowSession.getCurrentOperator().getName();
        flowRecord.currentOperatorIdentity = OperatorIdentity.of(flowSession.getCurrentOperator()).value();
        return flowRecord;
    }

    /**
     * 重置委托节点信息
     */
    public void resetDelegate(FlowRecord currentRecord) {
        this.delegateId = currentRecord.id;
    }

    /**
     * 判断是否委托
     */
    public boolean isDelegate() {
        return delegateId > 0;
    }

    /**
     * 清空委托节点信息
     */
    public void clearDelegate() {
        this.delegateId = 0;
    }

    /**
     * 撤销
     */
    public void revoke() {
        this.revoked = true;
    }


    /**
     * 设置为新的记录
     * <p>新记录尚未执行任何审批动作，不能继承触发节点生成的上游审批意见、签名及动作信息。
     */
    public void newRecord() {
        this.setAdvice(null);
        this.setSignKey(null);
        this.setActionId(null);
        // 新记录尚未被办理，不能继承上游记录的办理人信息（issue #306）
        this.clearHandleOperator();
    }

    /**
     * 清空办理人信息（issue #306）。
     * <p>记录回到「未办理」状态时调用，避免复用记录对象时把上一位办理人带到新的待办上。
     */
    public void clearHandleOperator() {
        this.handleOperatorId = 0;
        this.handleOperatorName = null;
        this.handleOperatorIdentity = OperatorIdentity.DEFAULT.value();
    }

    /**
     * 判断是否转交记录
     */
    public boolean isForward() {
        return forwardOperatorId > 0;
    }


    /**
     * 创建会话
     * @param repositoryHolder 资源持有者
     * @param workflow 流程设计器
     * @param currentOperator 当前操作人
     * @param formData 表单数据
     * @param advice 节点审批信息
     * @return FlowSession
     */
    public FlowSession createFlowSession(IRepositoryHolder repositoryHolder,
                                         Workflow workflow,
                                         IFlowOperator currentOperator,
                                         IFlowOperator createdOperator,
                                         IFlowOperator submitOperator,
                                         FormData formData,
                                         FlowAdvice advice) {
        long nodeInstanceFromId = this.resolveNodeInstanceFromId(repositoryHolder);
        List<FlowRecord> currentRecords = repositoryHolder.findCurrentNodeRecords(nodeInstanceFromId, this.getNodeId());
        IFlowNode currentNode = workflow.getFlowNode(nodeId);
        return new FlowSession(
                repositoryHolder,
                currentOperator,
                createdOperator,
                submitOperator,
                workflow,
                currentNode,
                advice.getAction(),
                formData,
                this,
                currentRecords,
                this.workRuntimeId,
                advice
        );
    }

    /**
     * 设置为已读
     */
    public void read() {
        this.readTime = System.currentTimeMillis();
    }

    /**
     * 流程结束
     */
    public void over() {
        this.title = "-";
        this.readTime = System.currentTimeMillis();
        this.currentOperatorId = -1;
        this.recordState = SATE_RECORD_DONE;
    }

    /**
     *  判断是否结束节点的记录
     */
    public boolean isNotEndNode() {
        return !EndNode.NODE_TYPE.equals(this.nodeType);
    }
}
