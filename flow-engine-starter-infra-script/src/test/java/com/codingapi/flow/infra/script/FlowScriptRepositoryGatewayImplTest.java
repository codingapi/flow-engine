package com.codingapi.flow.infra.script;

import com.codingapi.flow.gateway.FlowScriptRecord;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.context.ScriptKeyGeneratorContext;
import com.codingapi.script.context.ScriptKeyRefContext;
import com.codingapi.script.domain.ScriptKeyRef;
import com.codingapi.script.repository.ScriptKeyRefRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowScriptRepositoryGatewayImplTest {

    private final InMemoryRepository repository = new InMemoryRepository();
    private final AtomicLong sequence = new AtomicLong(1);
    private final FlowScriptRepositoryGatewayImpl gateway = new FlowScriptRepositoryGatewayImpl();

    @BeforeEach
    void setUp() {
        ScriptKeyRefContext.getInstance().register(repository);
        ScriptKeyGeneratorContext.getInstance().setScriptKeyGenerator(
                metaType -> String.format("%018d", sequence.getAndIncrement()));
    }

    @Test
    void should_save_and_load_with_key_backfill() {
        FlowScriptRef ref = FlowScriptRef.of("def run(request){return true}");

        FlowScriptRef saved = gateway.save(FlowScriptTypes.CONDITION, ref);

        assertNotNull(saved.key());
        assertEquals(18, saved.key().length());
        FlowScriptRef loaded = gateway.load(saved.key());
        assertNotNull(loaded);
        assertEquals(ref.content(), loaded.content());
        assertEquals(FlowScriptTypes.CONDITION, gateway.metaTypeOf(saved.key()));
    }

    @Test
    void should_save_all_and_bind_keys() {
        FlowScriptRef first = FlowScriptRef.of("def run(request){return 1}");
        FlowScriptRef second = FlowScriptRef.of("def run(request){return 2}");

        gateway.saveAll(List.of(
                new FlowScriptRecord(FlowScriptTypes.CONDITION, first),
                new FlowScriptRecord(FlowScriptTypes.ROUTER, second)));

        assertNotNull(first.key());
        assertNotNull(second.key());
        assertTrue(!first.key().equals(second.key()));
        assertEquals(first.content(), gateway.load(first.key()).content());
        assertEquals(FlowScriptTypes.ROUTER, gateway.metaTypeOf(second.key()));
    }

    @Test
    void should_delete_and_return_null_for_missing() {
        FlowScriptRef saved = gateway.save(FlowScriptTypes.ACTION_DISPLAY, FlowScriptRef.of("def run(request){return true}"));
        assertNotNull(saved.key());

        assertEquals(1, gateway.deleteByKeys(List.of(saved.key())));
        assertNull(gateway.load(saved.key()));
        gateway.deleteByKeys(List.of(saved.key()));
        assertNull(gateway.load(saved.key()));
        assertNull(gateway.save(null, null));
    }

    @Test
    void should_create_new_and_update_existing_in_one_save_all() {
        FlowScriptRef existing = gateway.save(FlowScriptTypes.CONDITION,
                FlowScriptRef.of("def run(request){return 'old'}"));
        String existingKey = existing.key();

        FlowScriptRef existingChanged = FlowScriptRef.of(existingKey,
                "def run(request){return 'updated'}");
        FlowScriptRef created = FlowScriptRef.of("def run(request){return 'new'}");

        gateway.saveAll(List.of(
                new FlowScriptRecord(FlowScriptTypes.CONDITION, existingChanged),
                new FlowScriptRecord(FlowScriptTypes.ROUTER, created)));

        assertEquals(existingKey, existingChanged.key(), "已有 key 的脚本必须走更新");
        assertEquals("def run(request){return 'updated'}", gateway.load(existingKey).content());
        assertNotNull(created.key(), "无 key 的脚本必须在保存时创建");
        assertEquals("def run(request){return 'new'}", gateway.load(created.key()).content());
        assertEquals(FlowScriptTypes.ROUTER, gateway.metaTypeOf(created.key()));
    }

    private static final class InMemoryRepository implements ScriptKeyRefRepository {

        private record Row(String metaType, ScriptKeyRef ref) {
        }

        private final Map<String, Row> rows = new ConcurrentHashMap<>();

        @Override
        public void save(String metaType, ScriptKeyRef scriptKeyRef) {
            rows.put(scriptKeyRef.key(), new Row(metaType, scriptKeyRef));
        }

        @Override
        public void saveDraft(String metaType, ScriptKeyRef scriptKeyRef) {
            rows.put(scriptKeyRef.key(), new Row(metaType, scriptKeyRef));
        }

        @Override
        public boolean markReady(String key) {
            return rows.containsKey(key);
        }

        @Override
        public int deleteDraftsBefore(long time) {
            return 0;
        }

        @Override
        public boolean updateContent(String metaType, ScriptKeyRef scriptKeyRef) {
            return rows.put(scriptKeyRef.key(), new Row(metaType, scriptKeyRef)) != null;
        }

        @Override
        public String getMetaType(String key) {
            Row row = rows.get(key);
            return row == null ? null : row.metaType();
        }

        @Override
        public ScriptKeyRef getByKey(String key) {
            Row row = rows.get(key);
            return row == null ? null : row.ref();
        }

        @Override
        public void delete(String key) {
            rows.remove(key);
        }

    }
}
