package com.codingapi.flow.pojo.request;

import com.codingapi.flow.exception.FlowValidationException;
import lombok.Data;

import java.util.List;

/**
 * 流程动作只读预检请求：对一批待办记录计算本次提交的下游审批人设定需求。
 *
 * <p>每条记录的结构与 {@link FlowActionRequest} 对齐，但不接收
 * {@code operatorSelectMap} / {@code operatorSelectOperators}。
 */
@Data
public class FlowActionPrecheckRequest {

    /**
     * 待预检的记录列表
     */
    private List<FlowActionPrecheckItem> records;


    /**
     * 覆盖审批人的操作人 id，由接口层统一注入当前会话操作人
     *
     * @param operatorId 操作人 id
     */
    public void updateOperatorId(long operatorId) {
        if (records == null) {
            return;
        }
        for (FlowActionPrecheckItem item : records) {
            if (item != null && item.getAdvice() != null) {
                item.getAdvice().setOperatorId(operatorId);
            }
        }
    }

    /**
     * 覆盖审批人的身份标识，由接口层统一注入当前会话身份
     *
     * @param operatorIdentity 身份标识，{@code null} 与空串等价（默认身份）
     */
    public void updateOperatorIdentity(String operatorIdentity) {
        if (records == null) {
            return;
        }
        for (FlowActionPrecheckItem item : records) {
            if (item != null && item.getAdvice() != null) {
                item.getAdvice().setOperatorIdentity(operatorIdentity);
            }
        }
    }

    public void verify() {
        if (records == null || records.isEmpty()) {
            throw FlowValidationException.required("records");
        }
        for (FlowActionPrecheckItem item : records) {
            if (item == null) {
                throw FlowValidationException.required("records");
            }
            item.verify();
        }
    }
}
