package com.codingapi.flow.gateway;

import com.codingapi.flow.cache.FlowOperatorLocalThreadCache;
import com.codingapi.flow.context.GatewayContext;
import com.codingapi.flow.mock.MockRepositoryHolder;
import com.codingapi.flow.factory.MyFlowServiceFactory;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.script.operator.OperatorScriptResultResolver;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * OperatorKey 网关契约测试（issue #315）。
 */
class FlowOperatorKeyGatewayTest {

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
    void should_load_mixed_identities_in_one_batch_and_keep_request_order() {
        RecordingGateway gateway = new RecordingGateway();
        GatewayContext.getInstance().setFlowOperatorGateway(gateway);
        List<OperatorKey> keys = List.of(
                OperatorKey.of(2, "department1"),
                OperatorKey.ofDefault(1),
                OperatorKey.of(1, "department2"),
                OperatorKey.of(2, "department1"));

        List<IFlowOperator> operators = GatewayContext.getInstance().findByKeys(keys);

        assertEquals(3, operators.size());
        assertEquals(2, operators.get(0).getUserId());
        assertEquals("department1", operators.get(0).getIdentity());
        assertEquals(1, operators.get(1).getUserId());
        assertEquals("", operators.get(1).getIdentity());
        assertEquals(1, operators.get(2).getUserId());
        assertEquals("department2", operators.get(2).getIdentity());
        assertEquals(1, gateway.batchCalls);
        assertEquals(3, gateway.lastKeys.size(), "重复参与人只应查询一次");
        assertEquals(0, gateway.singleCalls);
    }

    @Test
    void should_cache_each_operator_key_independently() {
        RecordingGateway gateway = new RecordingGateway();
        GatewayContext.getInstance().setFlowOperatorGateway(gateway);
        OperatorKey first = OperatorKey.of(1, "department1");
        OperatorKey second = OperatorKey.of(1, "department2");

        IFlowOperator firstOperator = GatewayContext.getInstance().getFlowOperator(first);
        IFlowOperator secondOperator = GatewayContext.getInstance().getFlowOperator(second);
        IFlowOperator cached = GatewayContext.getInstance().getFlowOperator(first);

        assertSame(firstOperator, cached);
        assertEquals("department1", firstOperator.getIdentity());
        assertEquals("department2", secondOperator.getIdentity());
        assertEquals(2, gateway.singleCalls);
    }

    @Test
    void should_derive_default_identity_queries_from_operator_key_contract() {
        RecordingGateway gateway = new RecordingGateway();
        GatewayContext.getInstance().setFlowOperatorGateway(gateway);

        IFlowOperator operator = gateway.get(1);
        List<IFlowOperator> operators = gateway.findByIds(List.of(2L, 1L));

        assertEquals("", operator.getIdentity());
        assertEquals(List.of(OperatorKey.ofDefault(1)), gateway.lastSingleKeys);
        assertEquals(List.of(OperatorKey.ofDefault(2), OperatorKey.ofDefault(1)), gateway.lastKeys);
        assertEquals(2, operators.size());
    }

    @Test
    void should_resolve_script_keys_with_one_mixed_identity_batch() {
        RecordingGateway gateway = new RecordingGateway();
        MyFlowServiceFactory factory = new MyFlowServiceFactory();
        MockRepositoryHolder holder = new MockRepositoryHolder(gateway, factory.workflowRepository);
        List<OperatorKey> keys = List.of(
                OperatorKey.of(2, "department1"),
                OperatorKey.ofDefault(1),
                OperatorKey.of(1, "department2"),
                OperatorKey.of(2, "department1"));

        List<IFlowOperator> operators = new OperatorScriptResultResolver(holder, "operatorLoad").resolve(keys);

        assertEquals(4, operators.size(), "解析结果应保留脚本返回顺序与重复项");
        assertEquals("department1", operators.get(0).getIdentity());
        assertEquals("", operators.get(1).getIdentity());
        assertEquals("department2", operators.get(2).getIdentity());
        assertSame(operators.get(0), operators.get(3));
        assertEquals(1, gateway.batchCalls);
        assertEquals(3, gateway.lastKeys.size());
        assertEquals(0, gateway.singleCalls);
    }

    @Test
    void should_not_expose_silent_identity_split_overloads() throws NoSuchMethodException {
        assertThrows(NoSuchMethodException.class,
                () -> FlowOperatorGateway.class.getMethod("get", long.class, String.class));
        assertThrows(NoSuchMethodException.class,
                () -> FlowOperatorGateway.class.getMethod("findByIds", List.class, String.class));
        assertThrows(NoSuchMethodException.class,
                () -> IRepositoryHolder.class.getMethod("getOperatorById", long.class, String.class));
        assertThrows(NoSuchMethodException.class,
                () -> IRepositoryHolder.class.getMethod("findOperatorByIds", List.class, String.class));
    }

    private static final class RecordingGateway implements FlowOperatorGateway {

        private final Map<OperatorKey, IFlowOperator> operators = new LinkedHashMap<>();
        private int singleCalls;
        private int batchCalls;
        private List<OperatorKey> lastSingleKeys;
        private List<OperatorKey> lastKeys;

        private RecordingGateway() {
            operators.put(OperatorKey.ofDefault(1), new User(1, "user1"));
            operators.put(OperatorKey.ofDefault(2), new User(2, "user2"));
            operators.put(OperatorKey.of(1, "department1"), User.withIdentity(1, "user1", "department1"));
            operators.put(OperatorKey.of(1, "department2"), User.withIdentity(1, "user1", "department2"));
            operators.put(OperatorKey.of(2, "department1"), User.withIdentity(2, "user2", "department1"));
        }

        @Override
        public IFlowOperator get(OperatorKey key) {
            singleCalls++;
            lastSingleKeys = List.of(key);
            return operators.get(key);
        }

        @Override
        public List<IFlowOperator> findByKeys(List<OperatorKey> keys) {
            batchCalls++;
            lastKeys = new ArrayList<>(keys);
            List<IFlowOperator> result = new ArrayList<>();
            for (OperatorKey key : keys) {
                IFlowOperator operator = operators.get(key);
                if (operator != null) {
                    result.add(operator);
                }
            }
            return result;
        }
    }
}
