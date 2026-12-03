package com.codingapi.example.gateway.impl;

import com.codingapi.example.entity.User;
import com.codingapi.example.repository.UserRepository;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@AllArgsConstructor
public class FlowOperatorGatewayImpl implements FlowOperatorGateway {

    private final UserRepository userRepository;

    @Override
    public IFlowOperator get(long id) {
        return userRepository.getUserById(id);
    }

    /**
     * 按身份获取操作者（issue #288）。
     *
     * <p>示例组织模型里身份就是「以哪个部门/岗位的身份参与流程」，不属于用户主数据，
     * 因此这里返回携带身份标识的**用户副本**，而不改写持久化上下文中的实体实例。
     * 真实项目应把身份替换为自己的组织模型（例如按部门 id 查询岗位任职关系）。
     */
    @Override
    public IFlowOperator get(long id, String identity) {
        if (OperatorIdentity.of(identity).isDefault()) {
            return get(id);
        }
        User user = userRepository.getUserById(id);
        return user == null ? null : user.withIdentity(OperatorIdentity.of(identity).value());
    }

    @Override
    public List<IFlowOperator> findByIds(List<Long> ids) {
        return userRepository.findUserByIdIn(ids)
                .stream()
                .map(user -> (IFlowOperator) user)
                .toList();
    }

    /**
     * 按统一身份批量获取操作者（issue #288 衍生 / #293）。
     *
     * <p>批量重载同样必须返回携带身份的副本：只覆盖单条 {@code get(id, identity)} 时，
     * 流程树、人员设定等批量路径会把身份退化为默认身份。
     */
    @Override
    public List<IFlowOperator> findByIds(List<Long> ids, String identity) {
        if (OperatorIdentity.of(identity).isDefault()) {
            return findByIds(ids);
        }
        String normalized = OperatorIdentity.of(identity).value();
        return userRepository.findUserByIdIn(ids)
                .stream()
                .map(user -> (IFlowOperator) user.withIdentity(normalized))
                .toList();
    }

}
