package com.codingapi.flow.script.operator;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.IRepositoryHolder;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 待回查的参与人集合（issue #303 / #311 P4）。
 *
 * <p>负责「一批 {@link OperatorKey} → 一批 {@link IFlowOperator}」的回查：
 * 将完整列表一次性批量查询，避免逐个回查造成 N+1；回查结果以
 * {@link OperatorKey#key()} 为键建立索引，供调用方按原顺序还原。
 *
 * <p>它替代了原先散在解析器里的 {@code batchResolve(...)} 私有函数：
 * 键集合与仓储都是它自己的状态，因此只需一个公有入口 {@link #load()}。
 */
final class PendingOperators {

    private final IRepositoryHolder repositoryHolder;

    /**
     * 用有序集合去重：同一 {@code (人员, 身份)} 只查一次，且保持首次出现顺序
     */
    private final Set<OperatorKey> keys = new LinkedHashSet<>();

    PendingOperators(IRepositoryHolder repositoryHolder) {
        this.repositoryHolder = repositoryHolder;
    }

    /**
     * 收集待回查的参与人标识
     *
     * @param key 参与人标识
     */
    void collect(OperatorKey key) {
        keys.add(key);
    }

    /**
     * 一次性批量回查完整的参与人标识列表。
     *
     * @return 参与人索引，键为 {@link OperatorKey#key()}
     */
    Map<String, IFlowOperator> load() {
        if (keys.isEmpty()) {
            return Map.of();
        }
        List<IFlowOperator> operators = repositoryHolder.findOperatorsByKeys(List.copyOf(keys));
        if (operators == null) {
            return Map.of();
        }
        Map<Long, List<IFlowOperator>> operatorsByUser = operators.stream()
                .collect(Collectors.groupingBy(IFlowOperator::getUserId));
        Map<String, IFlowOperator> resolved = new HashMap<>();
        for (OperatorKey requestedKey : keys) {
            List<IFlowOperator> candidates = operatorsByUser.getOrDefault(requestedKey.operatorId(), List.of());
            IFlowOperator matched = candidates.stream()
                    .filter(operator -> OperatorKey.of(operator).identityEquals(requestedKey.identity()))
                    .findFirst()
                    .orElse(null);
            if (matched == null && OperatorIdentity.of(requestedKey.identity()).isDefault() && !candidates.isEmpty()) {
                matched = candidates.get(0);
            }
            if (matched != null) {
                resolved.put(requestedKey.key(), matched);
            }
        }
        return resolved;
    }
}
