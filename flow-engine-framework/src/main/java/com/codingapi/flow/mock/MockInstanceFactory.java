package com.codingapi.flow.mock;

import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.mock.service.FlowRecordQueryMockService;
import com.codingapi.flow.repository.WorkflowRepository;
import com.codingapi.flow.service.FlowService;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 模拟示例构建工厂
 */
@Slf4j
public class MockInstanceFactory {

    private final Map<String, MockInstance> cache;

    @Getter
    private final static MockInstanceFactory instance = new MockInstanceFactory();

    private MockInstanceFactory() {
        this.cache = new ConcurrentHashMap<>();
    }

    public MockInstance create(FlowOperatorGateway flowOperatorGateway, WorkflowRepository workflowRepository ) {
        String key = FlowIDGeneratorGatewayContext.getInstance().generateMockKey();
        MockRepositoryHolder mockRepositoryHolder = new MockRepositoryHolder(flowOperatorGateway,workflowRepository);
        FlowService flowService = new FlowService(mockRepositoryHolder);
        FlowRecordQueryMockService flowRecordQueryMockService = new FlowRecordQueryMockService(mockRepositoryHolder);
        MockInstance mockInstance = new MockInstance(key, mockRepositoryHolder, flowService, flowRecordQueryMockService);
        this.cache.put(key, mockInstance);
        log.info("create mock:{}",key);
        return mockInstance;
    }

    public MockInstance getMockInstance(String key) {
        MockInstance mockInstance = this.cache.get(key);
        if (mockInstance != null) {
            mockInstance.updateExpiredTime();
        }
        return mockInstance;
    }

    /**
     * 获取有效的模拟实例；不存在或已过期时显式失败，禁止静默回落到真实仓储（issue #338）。
     *
     * @param key mock key
     * @return 模拟实例
     */
    public MockInstance getRequiredMockInstance(String key) {
        MockInstance mockInstance = getMockInstance(key);
        if (mockInstance == null) {
            throw FlowNotFoundException.mockInstance(key);
        }
        return mockInstance;
    }


    public void clear(String key) {
        MockInstance mockInstance = this.cache.remove(key);
        if (mockInstance != null) {
            mockInstance.cancel();
        }
        log.info("clear mock:{}",key);
    }

}
