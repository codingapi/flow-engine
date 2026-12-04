package com.codingapi.flow.gateway.impl;

import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.user.User;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UserGateway implements FlowOperatorGateway {

    private final Map<Long, User> cache = new HashMap<>();

    @Override
    public IFlowOperator get(OperatorKey key) {
        User user = cache.get(key.operatorId());
        if (user == null || OperatorIdentity.of(key.identity()).isDefault()) {
            return user;
        }
        return user.asIdentity(key.identity());
    }

    @Override
    public List<IFlowOperator> findByKeys(List<OperatorKey> keys) {
        List<IFlowOperator> operators = new ArrayList<>();
        for (OperatorKey key : keys) {
            IFlowOperator operator = get(key);
            if (operator != null) {
                operators.add(operator);
            }
        }
        return operators;
    }

    public void save(User user) {
        cache.put(user.getUserId(), user);
    }
}
