package com.codingapi.flow.pojo.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * 单条流程记录的预检结果。
 */
@Getter
@AllArgsConstructor
public class FlowActionPrecheckResult {

    /**
     * 记录id
     */
    private long recordId;

    /**
     * 本次提交仍需设定操作人的下游节点列表；空列表表示无需选人、可直接提交
     */
    private List<NodeOption> options;
}