package com.codingapi.flow.manager;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorIdentityContext;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.strategy.workflow.IWorkflowStrategy;
import com.codingapi.flow.strategy.workflow.InterfereStrategy;
import lombok.AllArgsConstructor;

import java.util.List;

/**
 * 流程策略管理
 */
@AllArgsConstructor
public class WorkflowStrategyManager {

    private final List<IWorkflowStrategy> strategies;


    public boolean isEnableInterfere() {
        InterfereStrategy interfereStrategy = getStrategy(InterfereStrategy.class);
        if (interfereStrategy != null) {
            return interfereStrategy.isEnable();
        }
        return false;
    }

    public boolean isEnableUrge() {
        InterfereStrategy interfereStrategy = getStrategy(InterfereStrategy.class);
        if (interfereStrategy != null) {
            return interfereStrategy.isEnable();
        }
        return false;
    }


    @SuppressWarnings("unchecked")
    public <T extends IWorkflowStrategy> T getStrategy(Class<T> clazz) {
        for (IWorkflowStrategy strategy : strategies) {
            if (strategy.getClass() == clazz) {
                return (T) strategy;
            }
        }
        return null;
    }

    /**
     * 验证操作者（默认身份）
     *
     * @param currentOperator  当前操作者
     * @param recordOperatorId 记录操作者id
     */
    public void verifyOperator(IFlowOperator currentOperator, long recordOperatorId) {
        this.verifyOperator(currentOperator, recordOperatorId, OperatorIdentity.DEFAULT.value());
    }

    /**
     * 验证操作者。
     *
     * <p>是否要求身份一致由 {@link OperatorIdentityContext} 决定（issue #297）：
     * <ul>
     *     <li>{@code STRICT}：参与人由 {@code (userId, identity)} 共同决定（issue #288）；</li>
     *     <li>{@code USER_ONLY}：只校验 userId，同一人换身份依然可以办理自己的待办。</li>
     * </ul>
     *
     * @param currentOperator       当前操作者
     * @param recordOperatorId      记录操作者id
     * @param recordOperatorIdentity 记录操作者身份标识，{@code null} 与空串等价
     */
    public void verifyOperator(IFlowOperator currentOperator, long recordOperatorId, String recordOperatorIdentity) {
        OperatorKey currentKey = currentOperator == null ? null : OperatorKey.of(currentOperator);
        boolean operatorMatched = OperatorIdentityContext.getInstance()
                .matches(currentKey, OperatorKey.of(recordOperatorId, recordOperatorIdentity));
        if (!this.isEnableInterfere()) {
            if (!operatorMatched) {
                throw FlowStateException.operatorNotMatch();
            }
        } else {
            if (!currentOperator.isFlowManager()) {
                if (!operatorMatched) {
                    throw FlowStateException.operatorNotMatch();
                }
            }
        }
    }
}
