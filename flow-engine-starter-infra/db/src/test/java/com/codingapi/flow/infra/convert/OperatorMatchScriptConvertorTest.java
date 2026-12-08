package com.codingapi.flow.infra.convert;

import com.codingapi.flow.gateway.FlowScriptExecutorGateway;
import com.codingapi.flow.context.FlowScriptGatewayContext;
import com.codingapi.flow.gateway.FlowScriptRecord;
import com.codingapi.flow.gateway.FlowScriptRepositoryGateway;
import com.codingapi.flow.infra.entity.convert.OperatorMatchScriptConvertor;
import com.codingapi.flow.script.node.OperatorMatchScript;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 流程创建人脚本从数据库 key 还原时必须带正文，否则设计器只拿到 key、编辑区为空。
 */
class OperatorMatchScriptConvertorTest {

    private static final String KEY = "MsqfgsQKmBXxhOkPfb";
    private static final String CONTENT = "def run(request){ return true }";

    private final OperatorMatchScriptConvertor convertor = new OperatorMatchScriptConvertor();

    @BeforeEach
    void setUp() {
        FlowScriptGatewayContext.getInstance().register(new NoopExecutor(), new Repository());
    }

    @AfterEach
    void tearDown() {
        FlowScriptGatewayContext.getInstance().clear();
    }

    @Test
    void should_load_content_when_converting_key_to_entity_attribute() {
        OperatorMatchScript script = convertor.convertToEntityAttribute(KEY);

        assertNotNull(script);
        assertNotNull(script.getScript());
        assertEquals(KEY, script.getScript().key());
        assertEquals(CONTENT, script.getScript().content());
    }

    @Test
    void should_write_key_to_database_column() {
        OperatorMatchScript script = new OperatorMatchScript(FlowScriptRef.of(KEY, CONTENT));

        assertEquals(KEY, convertor.convertToDatabaseColumn(script));
        assertNull(convertor.convertToDatabaseColumn(null));
    }

    @Test
    void should_return_null_for_blank_column() {
        assertNull(convertor.convertToEntityAttribute(null));
        assertNull(convertor.convertToEntityAttribute(""));
        assertNull(convertor.convertToEntityAttribute(" "));
    }

    private static final class Repository implements FlowScriptRepositoryGateway {
        @Override
        public FlowScriptRef load(String key) {
            return KEY.equals(key) ? FlowScriptRef.of(KEY, CONTENT) : null;
        }

        @Override
        public FlowScriptRef save(String metaType, FlowScriptRef ref) {
            return ref;
        }

        @Override
        public void saveAll(List<FlowScriptRecord> records) {
        }

        @Override
        public int deleteByKeys(Collection<String> keys) {
            return 0;
        }

        @Override
        public String metaTypeOf(String key) {
            return FlowScriptTypes.OPERATOR_MATCH;
        }
    }

    private static final class NoopExecutor implements FlowScriptExecutorGateway {
        @Override
        public <T> T invoke(String metaType, String content, Map<String, Object> binds, Object... args) {
            return null;
        }
    }
}
