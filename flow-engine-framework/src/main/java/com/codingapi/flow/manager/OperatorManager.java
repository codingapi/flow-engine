package com.codingapi.flow.manager;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 节点操作者管理（参与人集合）。
 *
 * <p>参与人由 {@code (userId, identity)} 共同标识（issue #288）：同一个人员的两个身份
 * 是两个不同的参与人，查找必须带上身份。身份为空时与历史「只比 userId」等价。
 *
 * <p>集合语义只有两个动作：构建时把列表归一化为 {@link OperatorKey} 集合，
 * 查询时判断「某人是否在集合中」。因此<b>只有一个公有查询入口</b>
 * {@link #match(IFlowOperator)}，不再提供「按 id 查、按 id + 身份查」这类互相重叠的重载——
 * 那会让调用方每次都要先做一次选择。
 */
public class OperatorManager {

    @Getter
    private final List<IFlowOperator> operators;

    /**
     * 参与人索引，用于 O(1) 判定
     */
    private final Set<OperatorKey> keys;

    public OperatorManager(List<IFlowOperator> operators) {
        if (operators != null && !operators.isEmpty()) {
            this.operators = operators.stream().filter(Objects::nonNull).toList();
        } else {
            this.operators = new ArrayList<>();
        }
        Set<OperatorKey> keySet = new HashSet<>(this.operators.size());
        for (IFlowOperator operator : this.operators) {
            keySet.add(OperatorKey.of(operator));
        }
        this.keys = keySet;
    }

    public boolean isEmpty() {
        return operators.isEmpty();
    }

    /**
     * 判断操作者是否在节点配置的操作者列表中。
     *
     * <p>按 {@code (userId, identity)} 严格匹配，<b>不受运行时匹配模式影响</b>：
     * 这里回答的是「节点配置的人里有没有他」。配置项本身就是「某个人以某个身份参与」，
     * 放宽到只比 id 会让「配置了部门A的张三」被部门B的张三命中，属于越权。
     *
     * @param operator 待判定的操作者
     * @return true 表示在配置的参与人集合中
     */
    public boolean match(IFlowOperator operator) {
        if (operator == null) {
            return false;
        }
        return keys.contains(OperatorKey.of(operator));
    }
}
