package com.codingapi.flow.pojo.request;

import com.codingapi.flow.exception.FlowValidationException;
import lombok.Data;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 流程预检请求（issue #296）
 * <p>
 * 用于在发起或提交前预测<b>直接下一节点</b>的审批人，不产生任何写入。
 * 发起场景传 {@code workCode}，审批场景传 {@code recordId}；两者同时存在时以 {@code recordId} 为准。
 */
@Data
public class FlowPrecheckRequest {

    /**
     * 流程定义编码（发起场景）
     */
    private String workCode;

    /**
     * 当前待办记录 id（审批场景）
     */
    private long recordId;

    /**
     * 本次操作的动作 id，用于解析当前节点的动作上下文
     */
    private String actionId;

    /**
     * 表单数据，用于执行取人脚本与分支条件
     */
    private Map<String, Object> formData;

    /**
     * 操作者 id，由接口层注入
     */
    private long operatorId;

    /**
     * 操作者身份标识，由接口层注入
     */
    private String operatorIdentity;

    /**
     * 是否为发起场景
     */
    public boolean isCreateScene() {
        return recordId <= 0;
    }

    public void verify() {
        if (recordId <= 0 && !StringUtils.hasText(workCode)) {
            throw FlowValidationException.required("workCode");
        }
    }
}
