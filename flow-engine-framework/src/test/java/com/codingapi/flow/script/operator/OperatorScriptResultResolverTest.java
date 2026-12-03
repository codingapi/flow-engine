package com.codingapi.flow.script.operator;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 取人脚本返回值解析测试（issue #303）
 *
 * <p>解析器只服务三种返回形态：{@code List<Long>}（默认身份）、{@code List<OperatorKey>}（按身份回查）、
 * {@code List<IFlowOperator>}（直接采用）。同一列表内允许混用，逐元素判定。
 */
class OperatorScriptResultResolverTest {

    private MyFlowServiceFactory factory;
    private User user1;
    private User user2;
    private CountingRepositoryHolder countingHolder;

    @BeforeEach
    void setUp() {
        factory = new MyFlowServiceFactory();
        user1 = new User(1, "lorne");
        user2 = new User(2, "张三");
        factory.userGateway.save(user1);
        factory.userGateway.save(user2);
        countingHolder = new CountingRepositoryHolder(factory.repositoryHolder);
    }

    /**
     * 存量形态：纯 {@code List<Long>} 保持默认身份，且顺序与脚本返回一致
     */
    @Test
    void should_keep_default_identity_and_order_when_script_returns_user_ids() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(), List.of(2L, 1L));

        assertEquals(2, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals(1, operators.get(1).getUserId());
        assertEquals(OperatorIdentity.DEFAULT, operators.get(0).getIdentity());
        assertEquals(OperatorIdentity.DEFAULT, operators.get(1).getIdentity());
    }

    /**
     * 新形态：{@code OperatorKey} 按身份回查，身份落到操作者上
     */
    @Test
    void should_apply_identity_when_script_returns_operator_keys() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(),
                List.of(OperatorKey.of(2, "department1"), OperatorKey.of(1, null)));

        assertEquals(2, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals("department1", operators.get(0).getIdentity());
        assertEquals(1, operators.get(1).getUserId());
        assertEquals(OperatorIdentity.DEFAULT, operators.get(1).getIdentity());
    }

    /**
     * 新形态：{@code IFlowOperator} 直接采用，不发生任何回查
     */
    @Test
    void should_use_operator_instance_directly_without_query() {
        IFlowOperator operator = User.withIdentity(2, "张三", "department1");

        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(), List.of(operator));

        assertEquals(1, operators.size());
        assertSame(operator, operators.get(0));
        assertEquals(0, countingHolder.batchQueryCount);
        assertEquals(0, countingHolder.singleQueryCount);
    }

    /**
     * 同一列表混用三种形态，按脚本返回顺序输出
     */
    @Test
    void should_resolve_mixed_forms_and_keep_script_order() {
        IFlowOperator direct = User.withIdentity(1, "lorne", "department3");

        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(),
                Arrays.asList(2L, OperatorKey.of(1, "department2"), direct));

        assertEquals(3, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals(OperatorIdentity.DEFAULT, operators.get(0).getIdentity());
        assertEquals(1, operators.get(1).getUserId());
        assertEquals("department2", operators.get(1).getIdentity());
        assertSame(direct, operators.get(2));
        assertEquals("department3", operators.get(2).getIdentity());
    }

    /**
     * 顶层单值：脚本不写 {@code []} 也能用
     */
    @Test
    void should_wrap_single_value_as_single_element() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(countingHolder.proxy(), 2L);

        assertEquals(1, operators.size());
        assertEquals(2, operators.get(0).getUserId());
    }

    /**
     * {@code null} 与空列表都表示「无人员」，不报错
     */
    @Test
    void should_return_empty_when_result_is_null_or_empty() {
        assertTrue(OperatorScriptResultResolver.resolve(countingHolder.proxy(), null).isEmpty());
        assertTrue(OperatorScriptResultResolver.resolve(countingHolder.proxy(), List.of()).isEmpty());
    }

    /**
     * 列表内的 {@code null} 元素跳过，不中断其余元素
     */
    @Test
    void should_skip_null_elements() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(), Arrays.asList(null, 2L));

        assertEquals(1, operators.size());
        assertEquals(2, operators.get(0).getUserId());
    }

    /**
     * 同一人的不同身份是两个参与人，不能被去重
     */
    @Test
    void should_not_merge_same_user_with_different_identity() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(),
                List.of(OperatorKey.of(1, "department1"), OperatorKey.of(1, "department2")));

        assertEquals(2, operators.size());
        assertEquals("department1", operators.get(0).getIdentity());
        assertEquals("department2", operators.get(1).getIdentity());
    }

    /**
     * 不支持的元素抛出带上下文的校验异常，而不是 {@code NumberFormatException}
     */
    @Test
    void should_throw_validation_exception_when_element_unsupported() {
        FlowValidationException exception = assertThrows(FlowValidationException.class,
                () -> OperatorScriptResultResolver.resolve(countingHolder.proxy(), List.of(new Object())));

        assertTrue(exception.getMessage().contains("java.lang.Object"),
                "异常消息应包含不支持的元素类型，实际：" + exception.getMessage());
        assertTrue(exception.getMessage().contains("OperatorKey"),
                "异常消息应提示支持的返回形态，实际：" + exception.getMessage());
    }

    /**
     * 数字字符串按人员 id 处理（Groovy 从表单/下游取到的 id 常是 String）
     */
    @Test
    void should_parse_numeric_string_as_user_id() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(), List.of("2"));

        assertEquals(1, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals(OperatorIdentity.DEFAULT, operators.get(0).getIdentity());
    }

    /**
     * 非正数人员 id（存量脚本用 {@code -1} 表示「无审批人」）跳过，不抛异常
     */
    @Test
    void should_skip_non_positive_user_id() {
        List<IFlowOperator> operators = OperatorScriptResultResolver.resolve(
                countingHolder.proxy(), List.of(-1L, 2L));

        assertEquals(1, operators.size());
        assertEquals(2, operators.get(0).getUserId());
    }

    /**
     * 批量回查按身份分组执行，避免逐个回查（N+1）
     */
    @Test
    void should_query_in_batches_grouped_by_identity() {
        OperatorScriptResultResolver.resolve(countingHolder.proxy(), List.of(
                OperatorKey.of(1, "department1"),
                OperatorKey.of(2, "department1"),
                OperatorKey.of(1, "department2"),
                2L));

        assertEquals(3, countingHolder.batchQueryCount);
        assertEquals(0, countingHolder.singleQueryCount);
    }

    /**
     * 统计回查次数的仓储代理，用于断言「对象形态不回查」与「按身份分组批量回查」
     */
    private static final class CountingRepositoryHolder {

        private final IRepositoryHolder delegate;
        private int batchQueryCount;
        private int singleQueryCount;

        private CountingRepositoryHolder(IRepositoryHolder delegate) {
            this.delegate = delegate;
        }

        private IRepositoryHolder proxy() {
            return (IRepositoryHolder) Proxy.newProxyInstance(
                    IRepositoryHolder.class.getClassLoader(),
                    new Class[]{IRepositoryHolder.class},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "findOperatorByIds" -> batchQueryCount++;
                            case "getOperatorById" -> singleQueryCount++;
                            default -> {
                            }
                        }
                        try {
                            return method.invoke(delegate, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    });
        }
    }
}
