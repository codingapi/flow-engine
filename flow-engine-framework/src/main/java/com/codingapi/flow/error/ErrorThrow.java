package com.codingapi.flow.error;

import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.operator.IFlowOperator;
import lombok.Getter;

import java.util.List;

/**
 * 异常流程配置，在节点没有匹配到人员时触发
 * <p>
 * 三种处理方式（issue #296）：
 * <ol>
 *     <li>{@link Type#NODE}：跳转到指定节点；</li>
 *     <li>{@link Type#OPERATORS}：使用指定的默认审批人员；</li>
 *     <li>{@link Type#PROMPT}：不跳转也不兜底，阻断本次操作并把提示信息交给调用方展示。</li>
 * </ol>
 * 前两种为历史能力，保持既有语义；{@link Type#PROMPT} 为新增语义，用于避免「静默回退到开始节点」
 * 造成发起人误以为流程已正常流转。
 */
@Getter
public class ErrorThrow {

    /**
     * 异常处理类型
     */
    public enum Type {
        /**
         * 跳转节点
         */
        NODE,
        /**
         * 指定默认审批人员
         */
        OPERATORS,
        /**
         * 异常提示（阻断并提示）
         */
        PROMPT
    }

    /**
     * 异常处理类型，未显式设置时由 {@link #isNode()} 等语义方法按字段推导
     */
    private Type type;

    /**
     * 跳转的节点
     */
    private IFlowNode node;

    /**
     * 默认审批人员
     */
    private List<IFlowOperator> operators;

    /**
     * 异常提示信息，仅 {@link Type#PROMPT} 使用
     */
    private String message;

    public void setType(Type type) {
        this.type = type;
    }

    public void setNode(IFlowNode node) {
        this.node = node;
        if (node != null) {
            this.type = Type.NODE;
        }
    }

    public void setOperators(List<IFlowOperator> operators) {
        this.operators = operators;
        if (operators != null && !operators.isEmpty()) {
            this.type = Type.OPERATORS;
        }
    }

    public void setMessage(String message) {
        this.message = message;
        if (this.node == null && (this.operators == null || this.operators.isEmpty())) {
            this.type = Type.PROMPT;
        }
    }

    /**
     * 创建异常提示结果
     *
     * @param message 提示信息，为空时由调用方使用兜底文案
     * @return 异常提示配置
     */
    public static ErrorThrow prompt(String message) {
        ErrorThrow errorThrow = new ErrorThrow();
        errorThrow.message = message;
        // 即使文案为空也保持 PROMPT 语义：类型由配置决定，不由文案是否为空决定
        errorThrow.type = Type.PROMPT;
        return errorThrow;
    }

    /**
     * 是否为节点跳转
     */
    public boolean isNode() {
        return node != null;
    }

    /**
     * 是否为异常提示
     */
    public boolean isPrompt() {
        return type == Type.PROMPT;
    }

    /**
     * 是否指定了默认审批人员
     */
    public boolean hasOperators() {
        return operators != null && !operators.isEmpty();
    }
}
