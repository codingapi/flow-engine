package com.codingapi.flow.script;

import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.script.gateway.FlowScriptExecutorGateway;
import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.gateway.FlowScriptRecord;
import com.codingapi.flow.script.gateway.FlowScriptRepositoryGateway;
import com.codingapi.flow.script.ref.FlowScriptMetadata;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.script.context.ScriptMetadataContext;
import com.codingapi.script.domain.ScriptMetadata;
import com.codingapi.script.executor.ScriptExecutor;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * framework 单测的脚本 Gateway 装配：
 * <ul>
 *     <li>内存仓储（18 字符 key）；</li>
 *     <li>真实 {@link ScriptExecutor}（test scope），验证框架与执行引擎的契约；</li>
 *     <li>把 flow 元数据注册到脚本库，但生产依赖树不包含脚本执行模块。</li>
 * </ul>
 */
public final class TestScriptSupport {

    private static final InMemoryRepositoryGateway REPOSITORY = new InMemoryRepositoryGateway();

    private static final ScriptExecutorExecutorGateway EXECUTOR = new ScriptExecutorExecutorGateway();

    private static volatile boolean metadataRegistered;

    private TestScriptSupport() {
    }

    public static synchronized void ensure() {
        if (!metadataRegistered) {
            registerMetadata();
            metadataRegistered = true;
        }
        // FlowScriptGatewayContextTest 等用例会主动 clear，这里按需重新注册，保证测试类之间隔离。
        if (!FlowScriptGatewayContext.getInstance().isRegistered()) {
            FlowScriptGatewayContext.getInstance().register(EXECUTOR, REPOSITORY);
        }
    }

    public static synchronized void reset() {
        ensure();
        REPOSITORY.clear();
    }

    public static InMemoryRepositoryGateway repository() {
        ensure();
        return REPOSITORY;
    }

    private static void registerMetadata() {
        for (FlowScriptMetadata metadata : FlowScriptTypes.metadata()) {
            ScriptMetadataContext.getInstance().register(toScriptMetadata(metadata));
        }
    }

    private static ScriptMetadata toScriptMetadata(FlowScriptMetadata metadata) {
        return ScriptMetadata.builder(metadata.getType())
                .description(metadata.getDescription())
                .method(metadata.getMethod())
                .returnType(metadata.getReturnType())
                .binds(metadata.getBinds())
                .requests(metadata.getRequests())
                .tag(metadata.getTag())
                .remark(metadata.getRemark())
                .build();
    }

    /**
     * 内存仓储：key 由流程 18 字符生成器产生。
     */
    public static final class InMemoryRepositoryGateway implements FlowScriptRepositoryGateway {

        private record Row(String metaType, FlowScriptRef ref) {
        }

        private final Map<String, Row> rows = new ConcurrentHashMap<>();

        @Override
        public FlowScriptRef load(String key) {
            Row row = rows.get(key);
            return row == null ? null : row.ref();
        }

        @Override
        public FlowScriptRef save(String metaType, FlowScriptRef ref) {
            if (ref == null) {
                return null;
            }
            if (ref.key() == null) {
                ref.bindKey(FlowIDGeneratorGatewayContext.getInstance().generateFlowScriptKey());
            }
            rows.put(ref.key(), new Row(metaType, ref));
            return ref;
        }

        @Override
        public void saveAll(List<FlowScriptRecord> records) {
            for (FlowScriptRecord record : records) {
                save(record.metaType(), record.ref());
            }
        }

        @Override
        public FlowScriptRef saveDraft(String metaType, FlowScriptRef ref) {
            return save(metaType, ref);
        }

        @Override
        public int deleteByKeys(Collection<String> keys) {
            int count = 0;
            for (String key : keys) {
                if (rows.remove(key) != null) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public String metaTypeOf(String key) {
            Row row = rows.get(key);
            return row == null ? null : row.metaType();
        }

        public FlowScriptRef get(String key) {
            return load(key);
        }

        public Set<String> keys() {
            return new LinkedHashSet<>(rows.keySet());
        }

        void clear() {
            rows.clear();
        }
    }

    /**
     * 真实脚本执行器（测试用）。
     */
    static final class ScriptExecutorExecutorGateway implements FlowScriptExecutorGateway {

        private final ScriptExecutor executor = new ScriptExecutor();

        @Override
        public <T> T invoke(String metaType, String content, Map<String, Object> binds, Object... args) {
            return executor.invoke(metaType, content, binds, args);
        }
    }
}
