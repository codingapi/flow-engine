package com.codingapi.flow.script.operator;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.IRepositoryHolder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 待回查的参与人集合（issue #303 / #311 P4）。
 *
 * <p>负责「一批 {@link OperatorKey} → 一批 {@link IFlowOperator}」的回查：
 * 先按身份分组，再一次批量查询，避免逐个回查造成 N+1；回查结果以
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
     * 按身份分组批量回查。
     *
     * @return 参与人索引，键为 {@link OperatorKey#key()}
     */
    Map<String, IFlowOperator> load() {
        if (keys.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Long>> operatorIdsByIdentity = new LinkedHashMap<>();
        for (OperatorKey key : keys) {
            operatorIdsByIdentity
                    .computeIfAbsent(key.identity(), identity -> new ArrayList<>())
                    .add(key.operatorId());
        }
        Map<String, IFlowOperator> resolved = new HashMap<>();
        operatorIdsByIdentity.forEach((identity, operatorIds) -> {
            List<IFlowOperator> operators = repositoryHolder.findOperatorByIds(operatorIds, identity);
            if (operators == null) {
                return;
            }
            for (IFlowOperator operator : operators) {
                resolved.put(OperatorKey.of(operator.getUserId(), identity).key(), operator);
            }
        });
        return resolved;
    }
}
