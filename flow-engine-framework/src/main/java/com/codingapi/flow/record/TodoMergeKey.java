package com.codingapi.flow.record;

import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorKey;

/**
 * 待办合并键（issue #295 / #311 P2）。
 *
 * <p>待办合并键是<b>复合键</b>：参与人 + 运行时实例 + 节点，与参与人键（{@link OperatorKey#key()}）
 * 不是同一个东西，因此单独成为一个模型，而不是在业务方法里手拼字符串。
 *
 * <p>本类是「待办合并键格式」的唯一定义点：格式规则（含是否追加身份后缀）全部收在这里，
 * {@code FlowRecord#getTodoKey()} 与 {@code FlowTodoMigrateService} 都复用它。
 * 这样「拼法」与「迁移」才不会各自漂移——历史上模式切换导致合并组一分为二、
 * 需要重建快照，根因就是键格式散在业务代码里。
 *
 * <p>格式：
 * <ul>
 *     <li>基础段 {@code {人员id}-{workRuntimeId}-{nodeId}}（历史格式，不可变）；</li>
 *     <li>{@link OperatorIdentityMatchMode#STRICT} 且身份非默认时追加 {@code #identity}；</li>
 *     <li>默认身份不追加，保证升级过程中存量待办的合并关系不断裂。</li>
 * </ul>
 *
 * @param operator     参与人标识
 * @param workRuntimeId 流程运行时实例 id
 * @param nodeId       节点 id
 * @param mode         参与人判定模式，决定键是否区分身份
 */
public record TodoMergeKey(OperatorKey operator, long workRuntimeId, String nodeId, OperatorIdentityMatchMode mode) {

    /**
     * 基础段之间的分隔符
     */
    static final String SEGMENT_SEPARATOR = "-";

    /**
     * 构建待办合并键
     *
     * @param operator      参与人标识
     * @param workRuntimeId 流程运行时实例 id
     * @param nodeId        节点 id
     * @param mode          参与人判定模式
     * @return 待办合并键
     */
    public static TodoMergeKey of(OperatorKey operator, long workRuntimeId, String nodeId,
                                  OperatorIdentityMatchMode mode) {
        return new TodoMergeKey(operator, workRuntimeId, nodeId, mode);
    }

    /**
     * 生成待办合并键字符串
     *
     * @return 合并键
     */
    public String value() {
        String base = operator.operatorId() + SEGMENT_SEPARATOR + workRuntimeId + SEGMENT_SEPARATOR + nodeId;
        if (!mode.identityDistinguishes()) {
            // 按人合并：身份只是脚本与留痕信息，参与合并会让同一人出现多条待办
            return base;
        }
        if (operator.identity().isEmpty()) {
            // 默认身份保持历史键格式，保证存量待办不断裂
            return base;
        }
        return base + OperatorIdentity.RESERVED_KEY_MARK + operator.identity();
    }
}
