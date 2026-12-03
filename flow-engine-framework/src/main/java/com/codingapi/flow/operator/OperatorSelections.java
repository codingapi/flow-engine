package com.codingapi.flow.operator;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 操作人选择集合：节点 id → 选定的参与人列表。
 *
 * <p>它存在的唯一理由是：同一个信息在请求里有两种表达——
 * {@code Map<String, List<Long>>}（只表达人员，默认身份）和
 * {@code Map<String, List<OperatorKey>>}（表达人员 + 身份）。
 *
 * <p>「携带身份的表达式优先」是一条业务规则，必须只有一个定义点，否则调用方会各自写
 * {@code if (keys != null) ... else ...}，两处一旦不一致就会出现「带身份设定被忽略」。
 * 因此把这条优先级收进本类，调用方只负责把两边的原始数据交进来。
 */
public final class OperatorSelections {

    private final Map<String, List<OperatorKey>> byNode;

    private OperatorSelections(Map<String, List<OperatorKey>> byNode) {
        this.byNode = byNode;
    }

    /**
     * 归并两种表达形式：携带身份的分配优先，其次仅人员 id 的分配（按默认身份）。
     *
     * <p>优先级是<b>整体</b>的，不是逐节点的：只要携带身份的分配非空，就以它为准，
     * 仅人员 id 的分配整体忽略。这与「请求只会用其中一种形式」的调用约定一致。
     *
     * @param byOperators   携带身份的分配，可为 {@code null}
     * @param byOperatorIds 仅人员 id 的分配，可为 {@code null}
     * @return 选择集合
     */
    public static OperatorSelections of(Map<String, List<OperatorKey>> byOperators,
                                        Map<String, List<Long>> byOperatorIds) {
        if (byOperators != null && !byOperators.isEmpty()) {
            return new OperatorSelections(copy(byOperators));
        }
        if (byOperatorIds == null || byOperatorIds.isEmpty()) {
            return empty();
        }
        Map<String, List<OperatorKey>> converted = new LinkedHashMap<>();
        byOperatorIds.forEach((nodeId, operatorIds) -> {
            if (operatorIds == null || operatorIds.isEmpty()) {
                return;
            }
            converted.put(nodeId, operatorIds.stream().map(OperatorKey::ofDefault).toList());
        });
        return new OperatorSelections(converted);
    }

    /**
     * 空选择
     *
     * @return 空集合
     */
    public static OperatorSelections empty() {
        return new OperatorSelections(Map.of());
    }

    public boolean isEmpty() {
        return byNode.isEmpty();
    }

    /**
     * 该节点是否有选择
     *
     * @param nodeId 节点 id
     * @return true 表示该节点选了人
     */
    public boolean hasSelection(String nodeId) {
        List<OperatorKey> selected = byNode.get(nodeId);
        return selected != null && !selected.isEmpty();
    }

    /**
     * 全部节点 id
     *
     * @return 节点 id 集合，保持插入顺序
     */
    public Set<String> nodeIds() {
        return new LinkedHashSet<>(byNode.keySet());
    }

    /**
     * 该节点选择的参与人
     *
     * @param nodeId 节点 id
     * @return 参与人列表，无选择时返回空列表
     */
    public List<OperatorKey> of(String nodeId) {
        List<OperatorKey> selected = byNode.get(nodeId);
        return selected == null ? List.of() : selected;
    }

    private static Map<String, List<OperatorKey>> copy(Map<String, List<OperatorKey>> source) {
        Map<String, List<OperatorKey>> copied = new LinkedHashMap<>();
        source.forEach((nodeId, operators) -> {
            if (operators == null || operators.isEmpty()) {
                return;
            }
            copied.put(nodeId, List.copyOf(operators));
        });
        return Collections.unmodifiableMap(copied);
    }
}
