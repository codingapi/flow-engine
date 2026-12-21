package com.codingapi.flow.pojo.request;

import com.codingapi.flow.exception.FlowValidationException;
import lombok.Data;

import java.util.Map;

/**
 * 流程动作预检的单条记录输入，字段与 {@link FlowActionRequest} 对齐
 * （recordId / formData / advice），但不包含操作人选择字段。
 */
@Data
public class FlowActionPrecheckItem {

    /**
     * 记录id
     */
    private long recordId;

    /**
     * 表单数据
     */
    private Map<String, Object> formData;

    /**
     * 审批意见（actionId、manualNodeId 等影响分支选择的字段）
     */
    private FlowActionPrecheckAdviceBody advice;


    public void verify() {
        if (recordId <= 0) {
            throw FlowValidationException.required("recordId");
        }
        if (formData == null || formData.isEmpty()) {
            throw FlowValidationException.required("formData");
        }
        if (advice == null) {
            throw FlowValidationException.required("advice");
        }
        advice.verify();
    }
}
