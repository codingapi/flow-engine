package com.codingapi.flow.context;

import com.codingapi.flow.cache.FlowOperatorLocalThreadCache;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.diagnostic.OperatorIdentityWarnLog;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class GatewayContext {

    @Getter
    private final static GatewayContext instance = new GatewayContext();

    private GatewayContext() {
    }

    @Setter
    @Getter
    private FlowOperatorGateway flowOperatorGateway;

    /**
     * 按人员 id 获取操作者（默认身份）。
     *
     * @param userId 人员 id
     * @return 操作者
     */
    public IFlowOperator getFlowOperator(long userId) {
        return this.getFlowOperator(userId, OperatorIdentity.DEFAULT.value());
    }

    /**
     * 按人员 id 与身份获取操作者（issue #288）。
     *
     * <p>身份为空（{@code null}/空串）时与 {@link #getFlowOperator(long)} 完全等价，
     * 保证存量调用链行为不变。
     *
     * @param userId   人员 id
     * @param identity 身份标识
     * @return 操作者
     */
    public IFlowOperator getFlowOperator(long userId, String identity) {
        IFlowOperator operator = FlowOperatorLocalThreadCache.getInstance()
                .get(userId, identity, () -> flowOperatorGateway.get(userId, identity));
        // 下游未覆盖带身份的取人方法时身份会被静默丢弃，这里补一条去重告警（issue #288 衍生 / #294）
        OperatorIdentityWarnLog.getInstance().warnOnce(userId, identity, operator);
        return operator;
    }

    public List<IFlowOperator> findByIds(List<Long> ids) {
        return FlowOperatorLocalThreadCache.getInstance().find(ids,(idList)-> flowOperatorGateway.findByIds(idList));
    }

    /**
     * 按身份批量获取操作者（issue #288 衍生 / #293）。
     *
     * <p>整批人员使用同一个身份，结果按 {@code (id, identity)} 缓存，
     * 避免多身份场景下同一批人员被逐条回查。
     *
     * @param ids      人员 id 列表
     * @param identity 身份标识，{@code null} 与空串等价（默认身份）
     * @return 操作者列表
     */
    public List<IFlowOperator> findByIds(List<Long> ids, String identity) {
        List<IFlowOperator> operators = FlowOperatorLocalThreadCache.getInstance()
                .find(ids, identity, (idList) -> flowOperatorGateway.findByIds(idList, identity));
        if (OperatorIdentity.of(identity).isDefault()) {
            return operators;
        }
        // 下游未覆盖带身份的批量重载时，批量结果会退化为默认身份（findByIds(ids) 的返回），
        // 这里逐条回退到单条按身份取人：正确实现会返回带身份的副本，未实现则由 OperatorIdentityWarnLog 告警。
        // 不做这一层兜底时，批量路径会把身份静默丢弃，且不会产生任何日志（issue #288 评审修复）。
        Map<Long, IFlowOperator> operatorById = new HashMap<>();
        if (operators != null) {
            for (IFlowOperator operator : operators) {
                operatorById.put(operator.getUserId(), operator);
            }
        }
        List<IFlowOperator> result = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            IFlowOperator operator = operatorById.get(id);
            if (operator == null || !OperatorIdentity.of(operator).same(OperatorIdentity.of(identity))) {
                operator = this.getFlowOperator(id, identity);
            }
            if (operator != null) {
                result.add(operator);
            }
        }
        return result;
    }

}
