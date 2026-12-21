package com.codingapi.flow.action.actions.service;

import com.codingapi.flow.pojo.response.NodeOption;
import lombok.Getter;

import java.util.List;

/**
 * 动作提交前的确认需求（人工分支选择 / 下游操作人设定）。
 *
 * <p>唯一真源：{@code PassAction} 的实际提交响应与只读预检共同使用本结果判断
 * 「是否需要用户确认」，避免两条路径各自推导导致预检结果与提交响应对齐失败。
 */
@Getter
public class ActionConfirmation {

    /**
     * 人工分支选项；仅当第一步需要人工选择下级分支时为非 null（可为空列表），
     * 否则固定为 {@code null} 哨兵，表示无需先选择分支。
     */
    private final List<NodeOption> manualNodeOptions;

    /**
     * 下游需要设定操作人的节点列表；空列表表示无需选人
     */
    private final List<NodeOption> operatorSelectOptions;

    private ActionConfirmation(List<NodeOption> manualNodeOptions, List<NodeOption> operatorSelectOptions) {
        this.manualNodeOptions = manualNodeOptions == null ? null : List.copyOf(manualNodeOptions);
        this.operatorSelectOptions = operatorSelectOptions == null ? List.of() : List.copyOf(operatorSelectOptions);
    }

    /**
     * 需要先人工选择下级分支。
     */
    public static ActionConfirmation manualNodeSelect(List<NodeOption> manualNodeOptions) {
        return new ActionConfirmation(manualNodeOptions == null ? List.of() : manualNodeOptions, List.of());
    }

    /**
     * 需要为下游节点设定操作人（options 为空表示无需确认）。
     */
    public static ActionConfirmation operatorSelect(List<NodeOption> operatorSelectOptions) {
        return new ActionConfirmation(null, operatorSelectOptions);
    }

    /**
     * 是否第一步需要人工选择下级分支。
     */
    public boolean isManualNodeSelectRequired() {
        return manualNodeOptions != null;
    }

    /**
     * 是否需要设定下游操作人。
     */
    public boolean hasOperatorSelectOptions() {
        return !operatorSelectOptions.isEmpty();
    }

    /**
     * 提交前是否需要用户确认（人工分支或下游选人任一存在）。
     */
    public boolean requiresConfirmation() {
        return isManualNodeSelectRequired() || hasOperatorSelectOptions();
    }
}
