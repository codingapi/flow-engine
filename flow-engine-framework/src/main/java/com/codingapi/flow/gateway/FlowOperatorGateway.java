package com.codingapi.flow.gateway;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;

import java.util.List;

/**
 * 流程操作者防腐层。
 *
 * <p>参与人统一由 {@link OperatorKey} 表达，避免人员 id 与身份拆分后丢失身份语义。
 */
public interface FlowOperatorGateway {

    /**
     * 按参与人标识获取操作者。
     *
     * @param key 参与人标识（人员 id + 身份）
     * @return 操作者，查不到时返回 {@code null}
     */
    IFlowOperator get(OperatorKey key);

    /**
     * 按参与人标识批量获取操作者，允许同一人员对应多个身份。
     *
     * <p>实现必须返回与入参身份一致的操作者；结果顺序按入参顺序，查不到的参与人跳过。
     *
     * @param keys 参与人标识列表
     * @return 操作者列表
     */
    List<IFlowOperator> findByKeys(List<OperatorKey> keys);

    /**
     * 按人员 id 获取默认身份操作者。
     *
     * @param id 人员 id
     * @return 操作者，查不到时返回 {@code null}
     */
    default IFlowOperator get(long id) {
        return get(OperatorKey.ofDefault(id));
    }

    /**
     * 按人员 id 批量获取默认身份操作者。
     *
     * @param ids 人员 id 列表
     * @return 操作者列表，顺序按入参顺序
     */
    default List<IFlowOperator> findByIds(List<Long> ids) {
        return findByKeys(ids.stream().map(OperatorKey::ofDefault).toList());
    }
}
