package com.codingapi.flow.script.operator;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.IRepositoryHolder;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 取人脚本返回值解析器（issue #303 / #311 P4）。
 *
 * <p>职责唯一：把脚本返回值解析为 {@link IFlowOperator} 列表，是
 * 「脚本返回值 → 流程参与人」的唯一边界。
 *
 * <p>依赖（仓储、脚本类型）经构造注入，一次构造完成一次解析：
 * <pre>{@code
 * new OperatorScriptResultResolver(holder, "operatorLoad").resolve(scriptResult);
 * }</pre>
 * 调用方不需要在多个重载之间做选择，也不需要每次把仓储再传一遍。
 *
 * <p>解析分三步，每一步都由独立对象承载：
 * <ol>
 *     <li><b>归一化</b>：集合 / 数组 / 单值 / {@code null} 统一为元素列表；</li>
 *     <li><b>元素化</b>：每个元素判定为 {@link OperatorScriptElement.Direct}（直接采用）
 *     或 {@link OperatorScriptElement.Pending}（按身份回查）；</li>
 *     <li><b>批量回查</b>：{@link PendingOperators} 一次提交完整的参与人标识列表，再按脚本返回顺序还原。</li>
 * </ol>
 * 允许同一列表内混用三种形态；输出顺序与脚本返回一致，保证多人审批的执行顺序稳定。
 *
 * @see OperatorScriptElement
 * @see PendingOperators
 */
public final class OperatorScriptResultResolver {

    private final IRepositoryHolder repositoryHolder;

    /**
     * 脚本类型标识，仅用于异常上下文
     */
    private final String scriptType;

    /**
     * @param repositoryHolder 仓储持有者，用于按身份回查参与人
     * @param scriptType       脚本类型标识（如 {@code operatorLoad} / {@code errorTrigger}），用于异常上下文
     */
    public OperatorScriptResultResolver(IRepositoryHolder repositoryHolder, String scriptType) {
        this.repositoryHolder = repositoryHolder;
        this.scriptType = scriptType;
    }

    /**
     * 解析脚本返回值。
     *
     * @param scriptResult 脚本返回值，支持集合 / 数组 / 单值 / {@code null}
     * @return 流程参与人列表，顺序与脚本返回一致
     * @throws FlowValidationException 返回值中存在不支持的元素
     */
    public List<IFlowOperator> resolve(Object scriptResult) {
        List<OperatorScriptElement> elements = parse(scriptResult);
        if (elements.isEmpty()) {
            return List.of();
        }
        PendingOperators pendingOperators = new PendingOperators(repositoryHolder);
        for (OperatorScriptElement element : elements) {
            if (element instanceof OperatorScriptElement.Pending pending) {
                pendingOperators.collect(pending.key());
            }
        }
        Map<String, IFlowOperator> resolved = pendingOperators.load();

        List<IFlowOperator> operators = new ArrayList<>(elements.size());
        for (OperatorScriptElement element : elements) {
            IFlowOperator operator = element.resolveFrom(resolved);
            if (operator != null) {
                operators.add(operator);
            }
        }
        return operators;
    }

    /**
     * 把脚本返回值解析为元素列表，跳过「无人员」的元素。
     */
    private List<OperatorScriptElement> parse(Object scriptResult) {
        List<Object> values = toValues(scriptResult);
        List<OperatorScriptElement> elements = new ArrayList<>(values.size());
        for (Object value : values) {
            OperatorScriptElement element = toElement(value);
            if (element != null && element.hasParticipant()) {
                elements.add(element);
            }
        }
        return elements;
    }

    /**
     * 单个返回值 → 元素；{@code null} 与空串返回 {@code null}（表示该元素无人员）。
     */
    private OperatorScriptElement toElement(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof IFlowOperator operator) {
            return new OperatorScriptElement.Direct(operator);
        }
        if (value instanceof OperatorKey key) {
            return new OperatorScriptElement.Pending(key);
        }
        if (value instanceof Number number) {
            return new OperatorScriptElement.Pending(OperatorKey.ofDefault(toUserId(number, value)));
        }
        if (value instanceof CharSequence text) {
            String trimmed = text.toString().trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            if (!isNumeric(trimmed)) {
                throw FlowValidationException.operatorScriptResultInvalid(
                        scriptType, value.getClass().getName(), trimmed);
            }
            return new OperatorScriptElement.Pending(OperatorKey.ofDefault(parseUserId(trimmed, value)));
        }
        throw FlowValidationException.operatorScriptResultInvalid(
                scriptType, value.getClass().getName(), String.valueOf(value));
    }

    /**
     * 把脚本返回值归一化为元素列表：集合 / 数组 / 单值 / {@code null}
     */
    private List<Object> toValues(Object scriptResult) {
        if (scriptResult == null) {
            return List.of();
        }
        if (scriptResult instanceof Collection<?> collection) {
            return new ArrayList<>(collection);
        }
        if (scriptResult.getClass().isArray()) {
            int length = Array.getLength(scriptResult);
            List<Object> values = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                values.add(Array.get(scriptResult, i));
            }
            return values;
        }
        List<Object> values = new ArrayList<>(1);
        values.add(scriptResult);
        return values;
    }

    private long toUserId(Number number, Object element) {
        double value = number.doubleValue();
        long userId = number.longValue();
        if (value != (double) userId) {
            throw FlowValidationException.operatorScriptResultInvalid(
                    scriptType, element.getClass().getName(), String.valueOf(element));
        }
        return userId;
    }

    private long parseUserId(String value, Object element) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw FlowValidationException.operatorScriptResultInvalid(
                    scriptType, element.getClass().getName(), value);
        }
    }

    private boolean isNumeric(String value) {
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
}
