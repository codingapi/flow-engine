package com.codingapi.flow.pojo.response;

import lombok.Getter;

import java.util.List;

/**
 * 单条流程记录的预检结果。
 *
 * <p>{@code options} 保持「本次提交仍需设定操作人的下游节点列表」原语义；
 * 若本次提交第一步实际需要人工选择下级分支（{@code MANUAL_NODE_SELECT}），
 * {@code manualNodeSelectRequired} 为 {@code true}，{@code options} 为空，
 * 可选分支放在 {@code manualNodeOptions} 中，与 {@code PassAction} 实际响应口径一致。
 */
@Getter
public class FlowActionPrecheckResult {

    /**
     * 记录id
     */
    private final long recordId;

    /**
     * 本次提交第一步是否需要先人工选择下级分支
     */
    private final boolean manualNodeSelectRequired;

    /**
     * 人工分支选项（仅 manualNodeSelectRequired=true 时有值）
     */
    private final List<NodeOption> manualNodeOptions;

    /**
     * 本次提交仍需设定操作人的下游节点列表；空列表表示无需选人、可直接提交
     */
    private final List<NodeOption> options;

    /**
     * 预检无法静态判定该动作的确认需求（例如自定义动作脚本动态决定目标动作）。
     * 为 true 时 options / manual options 均为空，客户端不得当作「无需确认」直接提交，
     * 应回退到正式提交/独立选择弹框流程。
     */
    private final boolean confirmationUndetermined;

    /**
     * 全参构造（唯一公有构造，业务创建请使用语义化静态工厂）。
     */
    public FlowActionPrecheckResult(long recordId,
                                    boolean manualNodeSelectRequired,
                                    List<NodeOption> manualNodeOptions,
                                    List<NodeOption> options,
                                    boolean confirmationUndetermined) {
        this.recordId = recordId;
        this.manualNodeSelectRequired = manualNodeSelectRequired;
        this.manualNodeOptions = manualNodeOptions == null ? List.of() : List.copyOf(manualNodeOptions);
        this.options = options == null ? List.of() : List.copyOf(options);
        this.confirmationUndetermined = confirmationUndetermined;
    }

    /**
     * 无需确认（或仅有下游选人需求）的预检结果。
     */
    public static FlowActionPrecheckResult of(long recordId, List<NodeOption> options) {
        return new FlowActionPrecheckResult(recordId, false, List.of(), options, false);
    }

    /**
     * 第一步需要人工选择下级分支的预检结果。
     */
    public static FlowActionPrecheckResult manualNodeSelect(long recordId, List<NodeOption> manualNodeOptions) {
        return new FlowActionPrecheckResult(recordId, true, manualNodeOptions, List.of(), false);
    }

    /**
     * 预检无法静态判定确认需求时的明确结果。
     */
    public static FlowActionPrecheckResult undetermined(long recordId) {
        return new FlowActionPrecheckResult(recordId, false, List.of(), List.of(), true);
    }
}
