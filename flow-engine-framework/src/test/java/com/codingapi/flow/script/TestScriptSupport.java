package com.codingapi.flow.script;

import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.context.ScriptKeyGeneratorContext;
import com.codingapi.script.context.ScriptKeyRefContext;
import com.codingapi.script.domain.ScriptKeyRef;
import com.codingapi.script.repository.ScriptKeyRefRepository;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * framework 单测的脚本仓储装配：内存仓储 + 18 位 key + 12 类元数据。
 */
public final class TestScriptSupport {

    private static final InMemoryScriptRepository REPOSITORY = new InMemoryScriptRepository();

    private static volatile boolean registered;

    private TestScriptSupport() {
    }

    public static synchronized void ensure() {
        FlowScriptTypes.ensureRegistered();
        if (!registered) {
            ScriptKeyRefContext.getInstance().register(REPOSITORY);
            ScriptKeyGeneratorContext.getInstance().setScriptKeyGenerator(
                    metaType -> FlowIDGeneratorGatewayContext.getInstance().generateFlowScriptKey());
            registered = true;
        }
    }

    public static synchronized void reset() {
        ensure();
        for (String key : java.util.List.copyOf(REPOSITORY.keys())) {
            ScriptKeyRefContext.getInstance().delete(key);
        }
        REPOSITORY.clear();
    }

    public static ScriptKeyRefRepository repository() {
        ensure();
        return REPOSITORY;
    }

    static final class InMemoryScriptRepository implements ScriptKeyRefRepository {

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
            Row row = rows.get(scriptKeyRef.key());
            if (row == null) {
                return false;
            }
            rows.put(scriptKeyRef.key(), new Row(row.metaType(), scriptKeyRef));
            return true;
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

        Set<String> keys() {
            return rows.keySet();
        }

        void clear() {
            rows.clear();
        }
    }
}
