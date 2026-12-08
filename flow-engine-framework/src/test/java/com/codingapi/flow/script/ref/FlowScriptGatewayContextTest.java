package com.codingapi.flow.script.ref;

import com.codingapi.flow.script.gateway.FlowScriptExecutorGateway;
import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.gateway.FlowScriptRecord;
import com.codingapi.flow.script.gateway.FlowScriptRepositoryGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowScriptGatewayContextTest {

    private final FlowScriptGatewayContext context = FlowScriptGatewayContext.getInstance();

    @AfterEach
    void tearDown() {
        context.clear();
    }

    @Test
    void should_fail_fast_when_not_registered() {
        context.clear();
        assertFalse(context.isRegistered());
        assertThrows(IllegalStateException.class, context::executor);
        assertThrows(IllegalStateException.class, context::repository);
    }

    @Test
    void should_register_and_expose_gateways() {
        FlowScriptExecutorGateway executor = new NoopExecutor();
        FlowScriptRepositoryGateway repository = new NoopRepository();

        context.register(executor, repository);

        assertTrue(context.isRegistered());
        assertSame(executor, context.executor());
        assertSame(repository, context.repository());
    }

    @Test
    void should_reject_null_registration() {
        assertThrows(IllegalArgumentException.class, () -> context.register(null, new NoopRepository()));
        assertThrows(IllegalArgumentException.class, () -> context.register(new NoopExecutor(), null));
    }

    private static final class NoopExecutor implements FlowScriptExecutorGateway {
        @Override
        public <T> T invoke(String metaType, String content, Map<String, Object> binds, Object... args) {
            return null;
        }
    }

    private static final class NoopRepository implements FlowScriptRepositoryGateway {
        @Override
        public FlowScriptRef load(String key) {
            return null;
        }

        @Override
        public FlowScriptRef save(String metaType, FlowScriptRef ref) {
            return ref;
        }

        @Override
        public void saveAll(List<FlowScriptRecord> records) {
        }

        @Override
        public FlowScriptRef saveDraft(String metaType, FlowScriptRef ref) {
            return ref;
        }

        @Override
        public int deleteByKeys(Collection<String> keys) {
            return 0;
        }

        @Override
        public String metaTypeOf(String key) {
            return null;
        }
    }
}
