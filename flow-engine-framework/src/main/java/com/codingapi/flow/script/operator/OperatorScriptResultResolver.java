package com.codingapi.flow.script.operator;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 取人脚本返回值解析器（issue #303）。
 *
 * <p>负责把脚本返回值统一解析为 {@link IFlowOperator} 列表，是「脚本返回值 → 流程参与人」的唯一边界。
 * 支持三种元素形态，允许同一列表内混用，逐元素判定：
 * <ol>
 *     <li>{@link IFlowOperator} —— 直接采用，不回查，身份取对象自带的 {@code getIdentity()}；</li>
 *     <li>{@link OperatorKey} —— 按身份分组批量回查，身份取 {@code key.identity()}；</li>
 *     <li>{@link Number}（含纯数字字符串）—— 按默认身份批量回查，保持存量脚本行为。</li>
 * </ol>
 *
 * <p>顶层允许非集合的单值（自动包装为单元素列表）与 {@code null}（视为无人员），
 * 便于存量脚本 {@code return request.getCreatedOperatorId()} 继续可用。
 *
 * <p>非正数的人员 id（存量脚本用 {@code -1} 表示「无审批人」）视为「该元素无人员」，直接跳过，
 * 不抛异常，保证「未匹配到审批人」仍由下游的异常处理逻辑接管。
 *
 * <p>回查按身份分组批量执行，避免逐个回查造成 N+1；结果按脚本返回顺序重排，
 * 保证多人审批的执行顺序稳定。
 *
 * @see OperatorKey
 */
public final class OperatorScriptResultResolver {

    /**
     * 默认脚本类型标识，仅用于异常上下文
     */
    private static final String DEFAULT_SCRIPT_TYPE = "operatorScript";

    private OperatorScriptResultResolver() {
    }

    /**
     * 解析脚本返回值（从会话中取仓储）。
     *
     * @param session      流程会话，不能为空
     * @param scriptResult 脚本返回值，支持集合 / 数组 / 单值 / {@code null}
     * @return 流程参与人列表，顺序与脚本返回一致
     */
    public static List<IFlowOperator> resolve(FlowSession session, Object scriptResult) {
        return resolve(session.getRepositoryHolder(), scriptResult, DEFAULT_SCRIPT_TYPE);
    }

    /**
     * 解析脚本返回值（从会话中取仓储，指定脚本类型用于异常上下文）。
     *
     * @param session      流程会话
     * @param scriptResult 脚本返回值
     * @param scriptType   脚本类型标识
     * @return 流程参与人列表
     */
    public static List<IFlowOperator> resolve(FlowSession session, Object scriptResult, String scriptType) {
        return resolve(session.getRepositoryHolder(), scriptResult, scriptType);
    }

    /**
     * 解析脚本返回值（指定仓储）。
     *
     * @param repositoryHolder 仓储持有者
     * @param scriptResult     脚本返回值
     * @return 流程参与人列表
     */
    public static List<IFlowOperator> resolve(IRepositoryHolder repositoryHolder, Object scriptResult) {
        return resolve(repositoryHolder, scriptResult, DEFAULT_SCRIPT_TYPE);
    }

    /**
     * 解析脚本返回值（指定仓储与脚本类型，用于异常上下文）。
     *
     * @param repositoryHolder 仓储持有者
     * @param scriptResult     脚本返回值
     * @param scriptType       脚本类型标识（如 {@code operatorLoad} / {@code errorTrigger}）
     * @return 流程参与人列表
     * @throws FlowValidationException 返回值中存在不支持的元素
     */
    public static List<IFlowOperator> resolve(IRepositoryHolder repositoryHolder,
                                             Object scriptResult,
                                             String scriptType) {
        List<Object> elements = toElements(scriptResult);
        if (elements.isEmpty()) {
            return List.of();
        }

        List<Slot> slots = new ArrayList<>(elements.size());
        List<OperatorKey> pendingKeys = new ArrayList<>();
        for (Object element : elements) {
            if (element == null) {
                continue;
            }
            if (element instanceof IFlowOperator operator) {
                if (!hasUserId(operator.getUserId())) {
                    continue;
                }
                slots.add(new Slot(operator, null));
                continue;
            }
            if (element instanceof OperatorKey key) {
                if (!hasUserId(key.operatorId())) {
                    continue;
                }
                slots.add(new Slot(null, key));
                pendingKeys.add(key);
                continue;
            }
            if (element instanceof Number number) {
                long userId = toUserId(number, element, scriptType);
                if (!hasUserId(userId)) {
                    continue;
                }
                OperatorKey key = OperatorKey.ofDefault(userId);
                slots.add(new Slot(null, key));
                pendingKeys.add(key);
                continue;
            }
            if (element instanceof CharSequence text) {
                String value = text.toString().trim();
                if (value.isEmpty()) {
                    continue;
                }
                if (!isNumeric(value)) {
                    throw FlowValidationException.operatorScriptResultInvalid(
                            scriptType, element.getClass().getName(), value);
                }
                long userId = parseUserId(value, element, scriptType);
                if (!hasUserId(userId)) {
                    continue;
                }
                OperatorKey key = OperatorKey.ofDefault(userId);
                slots.add(new Slot(null, key));
                pendingKeys.add(key);
                continue;
            }
            throw FlowValidationException.operatorScriptResultInvalid(
                    scriptType, element.getClass().getName(), String.valueOf(element));
        }

        if (slots.isEmpty()) {
            return List.of();
        }

        Map<String, IFlowOperator> resolved = batchResolve(repositoryHolder, pendingKeys);
        List<IFlowOperator> operators = new ArrayList<>(slots.size());
        for (Slot slot : slots) {
            if (slot.operator() != null) {
                operators.add(slot.operator());
                continue;
            }
            IFlowOperator operator = resolved.get(slot.key().key());
            if (operator != null) {
                operators.add(operator);
            }
        }
        return operators;
    }

    /**
     * 按身份分组批量回查，返回以 {@link OperatorKey#key()} 为键的操作者索引。
     *
     * @param repositoryHolder 仓储持有者
     * @param keys             待回查的操作者标识
     * @return 操作者索引
     */
    private static Map<String, IFlowOperator> batchResolve(IRepositoryHolder repositoryHolder,
                                                         List<OperatorKey> keys) {
        if (keys.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Long>> operatorIdsByIdentity = new LinkedHashMap<>();
        for (OperatorKey key : keys) {
            operatorIdsByIdentity
                    .computeIfAbsent(key.identity(), identity -> new ArrayList<>())
                    .add(key.operatorId());
        }
        Map<String, IFlowOperator> operatorMap = new HashMap<>();
        operatorIdsByIdentity.forEach((identity, operatorIds) -> {
            List<IFlowOperator> operators = repositoryHolder.findOperatorByIds(operatorIds, identity);
            if (operators == null) {
                return;
            }
            for (IFlowOperator operator : operators) {
                operatorMap.put(OperatorKey.of(operator.getUserId(), identity).key(), operator);
            }
        });
        return operatorMap;
    }

    /**
     * 把脚本返回值归一化为元素列表：集合 / 数组 / 单值 / {@code null}
     */
    private static List<Object> toElements(Object scriptResult) {
        if (scriptResult == null) {
            return List.of();
        }
        if (scriptResult instanceof Collection<?> collection) {
            return new ArrayList<>(collection);
        }
        if (scriptResult.getClass().isArray()) {
            int length = Array.getLength(scriptResult);
            List<Object> elements = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                elements.add(Array.get(scriptResult, i));
            }
            return elements;
        }
        List<Object> elements = new ArrayList<>(1);
        elements.add(scriptResult);
        return elements;
    }

    private static long toUserId(Number number, Object element, String scriptType) {
        double value = number.doubleValue();
        long userId = number.longValue();
        if (value != (double) userId) {
            throw FlowValidationException.operatorScriptResultInvalid(
                    scriptType, element.getClass().getName(), String.valueOf(element));
        }
        return userId;
    }

    private static long parseUserId(String value, Object element, String scriptType) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw FlowValidationException.operatorScriptResultInvalid(
                    scriptType, element.getClass().getName(), value);
        }
    }

    /**
     * 是否为有效人员 id。非正数（如存量脚本用 {@code -1} 表示「无审批人」）视为「该元素无人员」，
     * 直接跳过，保持历史行为并让下游继续走「未匹配到审批人」的异常处理。
     */
    private static boolean hasUserId(long userId) {
        return userId > 0;
    }

    private static boolean isNumeric(String value) {
        if (value.isEmpty()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (i == 0 && c == '-') {
                continue;
            }
            if (!Character.isDigit(c)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 输出位置的占位：直接采用的对象，或待回查的标识
     */
    private record Slot(IFlowOperator operator, OperatorKey key) {
    }
}
