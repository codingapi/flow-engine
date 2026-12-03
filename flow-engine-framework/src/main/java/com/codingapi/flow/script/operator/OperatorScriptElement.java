package com.codingapi.flow.script.operator;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;

import java.util.Map;

/**
 * 取人脚本返回值的元素（issue #303 / #311 P4）。
 *
 * <p>脚本可以返回三种元素形态，但差异只在「怎么拿到参与人」这一件事上：
 * <ul>
 *     <li>{@link Direct} —— 返回值本身就是参与人对象，直接采用，不回查；</li>
 *     <li>{@link Pending} —— 返回值只是一个 {@link OperatorKey}，需要按身份批量回查。</li>
 * </ul>
 * 差异收敛到这两个实现后，解析主流程不再需要五段 {@code instanceof} + {@code continue}，
 * 只需「解析成元素 → 批量回查 → 按序还原」三步。
 */
sealed interface OperatorScriptElement {

    /**
     * 该元素是否指向一个有效参与人。
     *
     * <p>非正数人员 id（存量脚本用 {@code -1} 表示「无审批人」）视为「该元素无人员」，
     * 由主流程跳过，不抛异常——「未匹配到审批人」仍由下游异常处理接管。
     *
     * @return true 表示该元素指向一个有效参与人
     */
    boolean hasParticipant();

    /**
     * 从回查结果中取出该元素对应的参与人。
     *
     * @param resolved 回查结果，以 {@link OperatorKey#key()} 为键
     * @return 参与人；回查不到时返回 {@code null}
     */
    IFlowOperator resolveFrom(Map<String, IFlowOperator> resolved);

    /**
     * 直接采用形态：脚本返回的已经是参与人对象（含其身份），不回查。
     *
     * @param operator 参与人对象
     */
    record Direct(IFlowOperator operator) implements OperatorScriptElement {

        @Override
        public boolean hasParticipant() {
            return operator.getUserId() > 0;
        }

        @Override
        public IFlowOperator resolveFrom(Map<String, IFlowOperator> resolved) {
            return operator;
        }
    }

    /**
     * 待回查形态：脚本只给出 {@code (人员id, 身份)}，参与人对象需要从仓储回查。
     *
     * @param key 参与人标识
     */
    record Pending(OperatorKey key) implements OperatorScriptElement {

        @Override
        public boolean hasParticipant() {
            return key.operatorId() > 0;
        }

        @Override
        public IFlowOperator resolveFrom(Map<String, IFlowOperator> resolved) {
            return resolved.get(key.key());
        }
    }
}
