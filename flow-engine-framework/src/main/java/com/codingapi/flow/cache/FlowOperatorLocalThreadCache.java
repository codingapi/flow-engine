package com.codingapi.flow.cache;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 流程操作者线程缓存。
 *
 * <p>缓存键由 {@link OperatorKey#key()} 产生，同一人员的不同身份各自缓存，互不覆盖。
 */
public class FlowOperatorLocalThreadCache {

    private final ThreadLocal<Map<String, IFlowOperator>> cache;

    private FlowOperatorLocalThreadCache() {
        this.cache = new ThreadLocal<>();
    }

    @Getter
    private final static FlowOperatorLocalThreadCache instance = new FlowOperatorLocalThreadCache();

    public void clear() {
        this.cache.remove();
    }

    private Map<String, IFlowOperator> getCache() {
        Map<String, IFlowOperator> operatorCaches = this.cache.get();
        if (operatorCaches == null) {
            operatorCaches = new HashMap<>();
        }
        return operatorCaches;
    }

    /**
     * 将操作者写入缓存，缓存键取自操作者自身的身份标识。
     */
    public void sync(IFlowOperator flowOperator) {
        Map<String, IFlowOperator> operatorCaches = this.getCache();
        operatorCaches.put(OperatorKey.of(flowOperator).key(), flowOperator);
        this.cache.set(operatorCaches);
    }

    /**
     * 读取默认身份操作者。
     */
    public IFlowOperator get(long id, Supplier<IFlowOperator> operatorLoader) {
        return this.get(OperatorKey.ofDefault(id), operatorLoader);
    }

    /**
     * 按参与人标识读取操作者，未命中时加载并回填缓存。
     */
    public IFlowOperator get(OperatorKey key, Supplier<IFlowOperator> operatorLoader) {
        Map<String, IFlowOperator> operatorCaches = this.getCache();
        IFlowOperator operator = operatorCaches.get(key.key());
        if (operator != null) {
            return operator;
        }

        operator = operatorLoader.get();
        if (operator != null && isIdentityMatched(operator, key)) {
            operatorCaches.put(key.key(), operator);
            this.cache.set(operatorCaches);
        }
        return operator;
    }

    /**
     * 默认身份保持历史兼容；显式非默认身份必须拿回身份一致的对象才可缓存。
     */
    private static boolean isIdentityMatched(IFlowOperator operator, OperatorKey requestedKey) {
        if (OperatorIdentity.of(requestedKey.identity()).isDefault()) {
            return true;
        }
        return OperatorKey.of(operator).identityEquals(requestedKey.identity());
    }

    /**
     * 批量读取默认身份操作者。
     */
    public List<IFlowOperator> find(List<Long> ids, IFlowOperatorFinder operatorFinder) {
        return this.find(ids.stream().map(OperatorKey::ofDefault).toList(),
                keys -> operatorFinder.find(keys.stream().map(OperatorKey::operatorId).toList()));
    }

    /**
     * 按参与人标识批量读取，支持同一人员对应多个身份。
     *
     * @param keys           参与人标识列表
     * @param operatorFinder 缓存未命中时的批量加载器
     * @return 操作者列表，按入参去重后的顺序返回，查不到的参与人跳过
     */
    public List<IFlowOperator> find(List<OperatorKey> keys, IFlowOperatorKeyFinder operatorFinder) {
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        List<OperatorKey> requestedKeys = keys.stream()
                .filter(key -> key != null && key.operatorId() > 0)
                .distinct()
                .toList();
        if (requestedKeys.isEmpty()) {
            return List.of();
        }

        Map<String, IFlowOperator> operatorCaches = getCache();
        List<OperatorKey> queryKeys = requestedKeys.stream()
                .filter(key -> !operatorCaches.containsKey(key.key()))
                .toList();

        if (!queryKeys.isEmpty()) {
            List<IFlowOperator> loaded = operatorFinder.findByKeys(queryKeys);
            if (loaded != null) {
                Map<Long, List<IFlowOperator>> operatorsByUser = loaded.stream()
                        .collect(Collectors.groupingBy(IFlowOperator::getUserId));
                for (OperatorKey requestedKey : queryKeys) {
                    List<IFlowOperator> candidates = operatorsByUser.getOrDefault(requestedKey.operatorId(), List.of());
                    IFlowOperator matched = candidates.stream()
                            .filter(operator -> OperatorKey.of(operator).identityEquals(requestedKey.identity()))
                            .findFirst()
                            .orElse(null);
                    if (matched == null && OperatorIdentity.of(requestedKey.identity()).isDefault()
                            && !candidates.isEmpty()) {
                        matched = candidates.get(0);
                    }
                    if (matched != null) {
                        operatorCaches.put(requestedKey.key(), matched);
                    }
                }
                this.cache.set(operatorCaches);
            }
        }

        List<IFlowOperator> result = new ArrayList<>();
        for (OperatorKey key : requestedKeys) {
            IFlowOperator operator = operatorCaches.get(key.key());
            if (operator != null) {
                result.add(operator);
            }
        }
        return result;
    }

    public interface IFlowOperatorFinder {

        List<IFlowOperator> find(List<Long> ids);
    }

    public interface IFlowOperatorKeyFinder {

        List<IFlowOperator> findByKeys(List<OperatorKey> keys);
    }
}
