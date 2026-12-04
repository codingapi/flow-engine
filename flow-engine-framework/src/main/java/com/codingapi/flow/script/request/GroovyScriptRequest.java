package com.codingapi.flow.script.request;

import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.form.FormData;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.session.FlowSession;

import java.util.List;
import java.util.Map;

/**
 * 流程groovy脚本请求对象 request
 * def run(request){
 * request.getOperatorName()
 * }
 */

public class GroovyScriptRequest {

    /**
     * 流程标题
     */
    private String workflowTitle;

    /**
     * 流程Id
     */
    private String workflowId;

    /**
     * 流程编码
     */
    private String workflowCode;

    /**
     * 当前节点名称
     */
    private String nodeName;

    /**
     * 当前节点类型
     */
    private String nodeType;

    /**
     * 表单字段值
     */
    private Map<String, Object> formData;

    /**
     * 流程创建人
     */
    private IFlowOperator createdOperator;

    /**
     * 当前审批人
     */
    private IFlowOperator currentOperator;

    /**
     * 流程审批人
     */
    private IFlowOperator submitOperator;


    private final FlowSession flowSession;

    /**
     * 从FlowSession构建请求对象（模板方法模式）
     *
     * @param session 流程会话（不能为null）
     */
    public GroovyScriptRequest(FlowSession session) {
        this.flowSession = session;
        // 提取操作人信息
        if (session.getCurrentOperator() != null) {
            this.currentOperator = session.getCurrentOperator();
        }

        // 提取创建人信息
        if (session.getCreatedOperator() != null) {
            this.createdOperator = session.getCreatedOperator();
        }

        // 提取提交人信息
        if (session.getSubmitOperator() != null) {
            this.submitOperator = session.getSubmitOperator();
        }

        // 提取流程信息
        if (session.getWorkflow() != null) {
            this.workflowId = session.getWorkflow().getId();
            this.workflowTitle = session.getWorkflow().getTitle();
            this.workflowCode = session.getWorkflow().getCode();
        }

        // 提取节点信息
        if (session.getCurrentNode() != null) {
            this.nodeName = session.getCurrentNode().getName();
            this.nodeType = session.getCurrentNode().getType();
        }

        // 提取表单数据
        if (session.getFormData() != null) {
            this.formData = session.getFormData().toMapData();
        }

    }

    
    public String getWorkflowTitle() {
        return workflowTitle;
    }

    
    public String getWorkflowId() {
        return workflowId;
    }

    
    public String getWorkflowCode() {
        return workflowCode;
    }

    
    public String getNodeName() {
        return nodeName;
    }

    
    public String getNodeType() {
        return nodeType;
    }

    
    public Map<String, Object> getFormData() {
        return formData;
    }

    /**
     * 重置当前流程表单数据
     *
     * @param formData 表单数据
     */
    
    public void resetFormData(
             Map<String, Object> formData) {
        flowSession.getFormData().reset(formData);
        this.formData = flowSession.getFormData().toMapData();
    }

    
    public IFlowOperator getCreatedOperator() {
        return createdOperator;
    }

    
    public IFlowOperator getCurrentOperator() {
        return currentOperator;
    }

    
    public IFlowOperator getSubmitOperator() {
        return submitOperator;
    }


    /**
     * 获取节点信息
     *
     * @param nodeId 节点id
     * @return 节点
     */
    
    public IFlowNode getNode( String nodeId) {
        return flowSession.getNode(nodeId);
    }

    /**
     * 是否流程管理员
     */
    
    public boolean isFlowManager() {
        return this.currentOperator.isFlowManager();
    }

    /**
     * 获取当前节点对象
     */
    
    public IFlowNode getCurrentNode() {
        return this.flowSession.getCurrentNode();
    }

    /**
     * 获取上一节点的审批人员Id列表。
     * <p>由 {@link FlowSession#loadPreviousNodeOperatorIds()} 提供能力，此处仅做透传。
     * 适用于后续节点需要复用前序节点审批人的场景，例如：
     * <pre>
     * def run(request){
     *     return request.findPreviousNodeOperatorIds()
     * }
     * </pre>
     *
     * @return 上一节点的审批人员Id列表，无法确定时返回空列表
     */
    
    public List<Long> findPreviousNodeOperatorIds() {
        return this.flowSession.loadPreviousNodeOperatorIds();
    }

    /**
     * 获取上一节点的审批人员列表（含身份，issue #303）。
     * <p>由 {@link FlowSession#loadPreviousNodeOperators()} 提供能力，此处仅做透传。
     * 与 {@link #findPreviousNodeOperatorIds()} 的区别：返回带身份的操作者，可直接作为取人脚本返回值。
     * <pre>
     * def run(request){
     *     return request.findPreviousNodeOperators()
     * }
     * </pre>
     *
     * @return 上一节点的审批人员列表，无法确定时返回空列表
     */
    
    public List<IFlowOperator> findPreviousNodeOperators() {
        return this.flowSession.loadPreviousNodeOperators();
    }

    /**
     * 获取当前操作对象
     */
    
    public IFlowAction getCurrentAction() {
        return this.flowSession.getCurrentAction();
    }

    /**
     * 是否模拟测试
     */
    
    public boolean isMock() {
        return this.flowSession.isMock();
    }

    /**
     * 流程创建者Id
     */
    
    public long getCreatedOperatorId() {
        return this.createdOperator.getUserId();
    }

    /**
     * 流程创建者名称
     */
    
    public String getCreatedOperatorName() {
        return this.createdOperator.getName();
    }


    /**
     * 流程审批者Id
     */
    
    public long getCurrentOperatorId() {
        return this.currentOperator.getUserId();
    }

    /**
     * 流程审批者名称
     */
    
    public String getCurrentOperatorName() {
        return this.currentOperator.getName();
    }

    /**
     * 流程审批者Id
     */
    
    public long getSubmitOperatorId() {
        return this.submitOperator.getUserId();
    }

    /**
     * 流程审批者名称
     */
    
    public String getSubmitOperatorName() {
        return this.submitOperator.getName();
    }


    /**
     * 流程创建者身份标识（issue #288）
     * <p>身份标识由下游自定义，框架不做解释；空串表示默认身份。
     * 可用于按部门、岗位等身份差异决定节点分支。
     *
     * @return 创建者身份标识
     */
    
    public String getCreatedOperatorIdentity() {
        return OperatorIdentity.of(this.createdOperator).value();
    }

    /**
     * 流程审批者身份标识（issue #288）
     *
     * @return 当前审批者身份标识
     */
    
    public String getCurrentOperatorIdentity() {
        return OperatorIdentity.of(this.currentOperator).value();
    }

    /**
     * 流程提交人身份标识（issue #288）
     *
     * @return 提交人身份标识
     */
    
    public String getSubmitOperatorIdentity() {
        return OperatorIdentity.of(this.submitOperator).value();
    }

    /**
     * 流程创建者标识（人员id + 身份，issue #303）
     * <p>取人脚本默认返回该对象，保证创建者以「发起时的身份」参与流程，而不是退化为默认身份。
     *
     * @return 创建者标识
     */
    
    public OperatorKey getCreatedOperatorKey() {
        return OperatorKey.of(this.createdOperator.getUserId(), OperatorIdentity.of(this.createdOperator).value());
    }

    /**
     * 流程审批者标识（人员id + 身份，issue #303）
     *
     * @return 当前审批者标识
     */
    
    public OperatorKey getCurrentOperatorKey() {
        return OperatorKey.of(this.currentOperator.getUserId(), OperatorIdentity.of(this.currentOperator).value());
    }

    /**
     * 流程提交人标识（人员id + 身份，issue #303）
     *
     * @return 提交人标识
     */
    
    public OperatorKey getSubmitOperatorKey() {
        return OperatorKey.of(this.submitOperator.getUserId(), OperatorIdentity.of(this.submitOperator).value());
    }


    /**
     * 获取开始节点
     *
     * @return 开始节点
     */
    
    public IFlowNode getStartNode() {
        return flowSession.getStartNode();
    }


    /**
     * 转换为当前流程的请求对象
     *
     * @return 流程请求对象
     */
    
    public FlowCreateRequest toCreateRequest() {
        return flowSession.toCreateRequest();
    }

    /**
     * 创建流程请求，用于自流程的创建
     *
     * @param workCode   流程设计流程workCode
     * @param operatorId 流程发起人id
     * @param actionId   动作类型
     * @param formData   流程数据
     */
    
    public FlowCreateRequest toCreateRequest(
             String workCode,
             long operatorId,
             String actionId,
             String formData) {
        return flowSession.toCreateRequest(workCode, operatorId, actionId, formData);
    }

    /**
     * 创建流程请求，用于自流程的创建（支持手动传入流程标题）
     *
     * @param workCode   流程设计流程workCode
     * @param operatorId 流程发起人id
     * @param actionId   动作类型
     * @param formData   流程数据
     * @param workTitle  手动传入的流程标题；为空时回落流程定义标题
     */
    
    public FlowCreateRequest toCreateRequest(
             String workCode,
             long operatorId,
             String actionId,
             String formData,
             String workTitle) {
        return flowSession.toCreateRequest(workCode, operatorId, actionId, formData, workTitle);
    }

    /**
     * 创建流程请求，用于自流程的创建
     *
     * @param workCode 流程设计流程workCode
     * @param operatorId 流程发起人id
     * @param actionId 动作类型
     * @param formData 流程数据
     */
    
    public FlowCreateRequest toCreateRequest( String workCode,
                                              long operatorId,
                                              String actionId,
                                              Map<String, Object> formData) {
        return flowSession.toCreateRequest(workCode, operatorId, actionId, formData);
    }

    /**
     * 创建流程请求，用于自流程的创建（支持手动传入流程标题）
     *
     * @param workCode   流程设计流程workCode
     * @param operatorId 流程发起人id
     * @param actionId   动作类型
     * @param formData   流程数据
     * @param workTitle  手动传入的流程标题；为空时回落流程定义标题
     */
    
    public FlowCreateRequest toCreateRequest( String workCode,
                                              long operatorId,
                                              String actionId,
                                              Map<String, Object> formData,
                                              String workTitle) {
        return flowSession.toCreateRequest(workCode, operatorId, actionId, formData, workTitle);
    }


    /**
     * 获取表单字段值（Groovy脚本调用）
     *
     * @param fieldCode 字段Code
     * @return 字段值
     */
    
    public Object getFormData( String fieldCode) {
        return flowSession.getFormData(fieldCode);
    }

    /**
     * 获取子表单的数据
     *
     * @param subFormCode 子表单code
     * @return 子表单数据列表
     */
    
    public List<Map<String, Object>> getSubFormData( String subFormCode) {
        return flowSession.getFormData().getSubDataBody(subFormCode)
                .stream()
                .map(FormData.DataBody::toMapData)
                .toList();
    }

    /**
     * 查询指定子流程节点已经结束的最终记录。
     */
    
    public List<FlowRecord> findSubProcessRecords(
             String subProcessNodeId) {
        return flowSession.findSubProcessRecords(subProcessNodeId);
    }

    /**
     * 获取本次子流程节点创建的实例总数。
     */
    
    public int getSubProcessTotal() {
        return flowSession.getSubProcessTotal();
    }

    /**
     * 获取本次刚结束的子流程最终记录。
     */
    
    public FlowRecord getCurrentSubProcessRecord() {
        return flowSession.getCurrentSubProcessRecord();
    }
}
