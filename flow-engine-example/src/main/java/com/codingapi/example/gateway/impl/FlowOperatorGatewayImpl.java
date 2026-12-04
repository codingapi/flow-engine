package com.codingapi.example.gateway.impl;

import com.codingapi.example.entity.User;
import com.codingapi.example.repository.UserRepository;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@AllArgsConstructor
public class FlowOperatorGatewayImpl implements FlowOperatorGateway {

    private final UserRepository userRepository;

    /**
     * 身份不属于用户主数据，因此返回携带身份的副本，不改写持久化实体。
     */
    @Override
    public IFlowOperator get(OperatorKey key) {
        User user = userRepository.getUserById(key.operatorId());
        return withIdentity(user, key.identity());
    }

    @Override
    public List<IFlowOperator> findByKeys(List<OperatorKey> keys) {
        List<Long> ids = keys.stream().map(OperatorKey::operatorId).distinct().toList();
        Map<Long, User> usersById = userRepository.findUserByIdIn(ids).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));
        List<IFlowOperator> operators = new ArrayList<>();
        for (OperatorKey key : keys) {
            IFlowOperator operator = withIdentity(usersById.get(key.operatorId()), key.identity());
            if (operator != null) {
                operators.add(operator);
            }
        }
        return operators;
    }

    private IFlowOperator withIdentity(User user, String identity) {
        if (user == null) {
            return null;
        }
        return OperatorIdentity.of(identity).isDefault() ? user : user.withIdentity(identity);
    }
}
