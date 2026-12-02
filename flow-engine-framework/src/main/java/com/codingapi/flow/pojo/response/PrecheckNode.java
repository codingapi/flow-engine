package com.codingapi.flow.pojo.response;

import com.codingapi.flow.operator.IFlowOperator;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 下一节点审批人预检结果（issue #296）
 * <p>
 * 用于把「下一节点的人从哪来、是否已确定、还需要谁选」如实告诉调用方：
 * <ul>
 *     <li>{@code SCRIPT}：人员由取人脚本解析，{@code resolved=true} 时 {@code operators} 有值；</li>
 *     <li>{@code INITIATOR_SELECT} / {@code APPROVER_SELECT}：人员尚未指定时
 *     {@code resolved=false}、{@code selectable=true}，{@code candidates} 为可选范围
 *     （为空表示不限范围，可选任意人）。</li>
 * </ul>
 * 预检只读，不生成记录、不推送事件，也不因人员为空抛业务异常；
 * {@code message} 仅透传流程配置的异常提示文案。
 */
@Data
public class PrecheckNode {

    /**
     * 节点 id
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
     * 操作人选择方式：SCRIPT / INITIATOR_SELECT / APPROVER_SELECT
     */
    private String selectType;

    /**
     * 审批人是否已确定
     */
    private boolean resolved;

    /**
     * 已确定/解析出的审批人
     */
    private List<IFlowOperator> operators = new ArrayList<>();

    /**
     * 可选人员范围，仅 {@code resolved=false} 且需要用户选择时有意义；为空表示不限范围
     */
    private List<IFlowOperator> candidates = new ArrayList<>();

    /**
     * 最大可选人数，-1 表示不限制
     */
    private int maxOperatorCount = -1;

    /**
     * 是否需要用户为该节点选择审批人
     */
    private boolean selectable;

    /**
     * 预检过程是否出现异常（脚本执行失败等），异常不会中断其余节点
     */
    private boolean error;

    /**
     * 异常提示文案或预检失败原因
     */
    private String message;
}
