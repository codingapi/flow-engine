package com.codingapi.flow.context;

import com.codingapi.flow.cache.FlowOperatorLocalThreadCache;
import com.codingapi.flow.diagnostic.OperatorIdentityWarnLog;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class GatewayContext {

    @Getter
    private final static GatewayContext instance = new GatewayContext();

    private GatewayContext() {
    }

    @Setter
    @Getter
    private FlowOperatorGateway flowOperatorGateway;

    /**
     * 获取默认身份操作者。
     */
    public IFlowOperator getFlowOperator(long userId) {
        return getFlowOperator(OperatorKey.ofDefault(userId));
    }

    /**
     * 按参与人标识获取操作者。
     */
    public IFlowOperator getFlowOperator(OperatorKey key) {
        IFlowOperator operator = FlowOperatorLocalThreadCache.getInstance()
                .get(key, () -> flowOperatorGateway.get(key));
        OperatorIdentityWarnLog.getInstance().warnOnce(key.operatorId(), key.identity(), operator);
        return operator;
    }

    /**
     * 批量获取默认身份操作者。
     */
    public List<IFlowOperator> findByIds(List<Long> ids) {
        return findByKeys(ids.stream().map(OperatorKey::ofDefault).toList());
    }

    /**
     * 按参与人标识批量获取操作者，允许同一人员对应多个身份。
     */
    public List<IFlowOperator> findByKeys(List<OperatorKey> keys) {
        return FlowOperatorLocalThreadCache.getInstance().find(keys, missingKeys -> {
            List<IFlowOperator> loaded = flowOperatorGateway.findByKeys(missingKeys);
            warnMismatchedIdentities(missingKeys, loaded);
            return loaded;
        });
    }

    private void warnMismatchedIdentities(List<OperatorKey> keys, List<IFlowOperator> operators) {
        if (operators == null || operators.isEmpty()) {
            return;
        }
        Map<Long, List<IFlowOperator>> operatorsByUser = operators.stream()
                .collect(Collectors.groupingBy(IFlowOperator::getUserId));
        for (OperatorKey key : keys) {
            List<IFlowOperator> candidates = operatorsByUser.getOrDefault(key.operatorId(), List.of());
            IFlowOperator resolved = candidates.stream()
                    .filter(operator -> OperatorKey.of(operator).identityEquals(key.identity()))
                    .findFirst()
                    .orElse(candidates.isEmpty() ? null : candidates.get(0));
            OperatorIdentityWarnLog.getInstance().warnOnce(key.operatorId(), key.identity(), resolved);
        }
    }
}
