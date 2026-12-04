package com.codingapi.flow.cache;

import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 按 OperatorKey 批量取人的缓存与网关契约测试（issue #315）。
 */
class FlowOperatorBulkIdentityTest {

    private FlowOperatorLocalThreadCache cache;
    private FlowOperatorGateway previousGateway;

    @BeforeEach
    void setUp() {
        cache = FlowOperatorLocalThreadCache.getInstance();
        cache.clear();
        previousGateway = GatewayContext.getInstance().getFlowOperatorGateway();
    }

    @AfterEach
    void tearDown() {
        GatewayContext.getInstance().setFlowOperatorGateway(previousGateway);
        cache.clear();
    }

    @Test
    void should_isolate_bulk_load_by_operator_key() {
        User department1 = User.withIdentity(1, "user1", "department1");
        User department2 = User.withIdentity(1, "user1", "department2");
        AtomicInteger loads = new AtomicInteger();
        OperatorKey firstKey = OperatorKey.of(1, "department1");
        OperatorKey secondKey = OperatorKey.of(1, "department2");

        List<IFlowOperator> first = cache.find(List.of(firstKey), keys -> {
            loads.incrementAndGet();
            return List.of(department1);
        });
        List<IFlowOperator> second = cache.find(List.of(secondKey), keys -> {
            loads.incrementAndGet();
            return List.of(department2);
        });
        List<IFlowOperator> again = cache.find(List.of(firstKey), keys -> {
            loads.incrementAndGet();
            return List.of();
        });

        assertSame(department1, first.get(0));
        assertSame(department2, second.get(0));
        assertSame(department1, again.get(0));
        assertEquals(2, loads.get(), "同一参与人重复加载应命中缓存");
    }

    @Test
    void should_share_cache_with_legacy_bulk_load_for_default_identity() {
        User user = new User(3, "user3");

        List<IFlowOperator> loaded = cache.find(List.of(3L), ids -> List.of(user));

        assertSame(user, loaded.get(0));
        assertSame(user, cache.get(3, () -> null));
    }

    @Test
    void should_not_return_or_cache_operator_with_mismatched_identity() {
        FlowOperatorGateway gateway = new FlowOperatorGateway() {
            @Override
            public IFlowOperator get(OperatorKey key) {
                return new User(key.operatorId(), "user" + key.operatorId());
            }

            @Override
            public List<IFlowOperator> findByKeys(List<OperatorKey> keys) {
                return keys.stream().map(key -> (IFlowOperator) new User(key.operatorId(), "user" + key.operatorId())).toList();
            }
        };
        GatewayContext.getInstance().setFlowOperatorGateway(gateway);

        List<IFlowOperator> operators = GatewayContext.getInstance().findByKeys(List.of(OperatorKey.of(1, "department1")));

        assertTrue(operators.isEmpty(), "身份不一致的结果不能作为 requested key 的查询结果返回");
        assertNull(cache.get(OperatorKey.of(1, "department1"), () -> null), "错误身份对象不能污染缓存");
    }

    @Test
    void should_not_cache_single_load_result_with_mismatched_identity() {
        User defaultUser = new User(7, "user7");
        User identityUser = User.withIdentity(7, "user7", "department1");
        OperatorKey key = OperatorKey.of(7, "department1");

        IFlowOperator first = cache.get(key, () -> defaultUser);
        assertSame(defaultUser, first);
        assertNull(cache.get(key, () -> null), "身份不一致的加载结果不能登记缓存");

        IFlowOperator second = cache.get(key, () -> identityUser);
        assertSame(identityUser, second);
        assertSame(identityUser, cache.get(key, () -> null));
    }
}
