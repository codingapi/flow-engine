package com.codingapi.flow.script.ref;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.script.domain.ScriptKeyRef;
import lombok.Getter;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * 实例对象的脚本正文批量持久化。
 * <p>
 * 对应「业务对象持 {@code ScriptKeyRef}、JSON 里只存 key」之后的两个必要动作：
 * <ul>
 *     <li>{@link #persist(Object)}：把实例上「有正文、还没有 key」的脚本一次性落库并回填 key，
 *     必须在流程定义序列化之前调用，否则 JSON 里写出来的 key 是空的；</li>
 *     <li>{@link #copyForNewVersion(Object)}：保存新版本时，把每个槽位复制成一个新 key 的脚本，
 *     保持版本之间的脚本互不影响（旧版本继续引用旧 key）。</li>
 * </ul>
 * 两个动作都按对象图扫描，不依赖具体节点/策略类型，新增槽位无需改这里。
 */
public class FlowScriptBatchPersister {

    @Getter
    private final static FlowScriptBatchPersister instance = new FlowScriptBatchPersister();

    private FlowScriptBatchPersister() {
    }

    /**
     * 批量持久化实例上的脚本正文，并就地回填 key。
     * <p>
     * 只有「有正文且 key 为空」的槽位会被写入；已是 key 引用（正文不在业务对象上）的槽位跳过，
     * 正文由编辑器按 key 单独保存。同一个 {@code ScriptKeyRef} 出现在多个槽位时直接报错，
     * 因为回填 key 会作用在共享实例上，一次保存就把所有槽位串成同一个 key。
     *
     * @param root 对象图根节点（版本或流程对象）
     * @return 本次落库的脚本数量
     */
    public int persist(Object root) {
        List<FlowScriptRefField> fields = FlowScriptRefFieldScanner.getInstance().scan(root);
        assertNotShared(fields);

        int persisted = 0;
        FlowScriptKeyGateway gateway = FlowScriptKeyGatewayContext.getInstance().gateway();
        for (FlowScriptRefField field : fields) {
            ScriptKeyRef ref = field.ref();
            if (ref.content() == null || ref.content().isBlank()) {
                continue;
            }
            if (ref.key() == null) {
                ref.bindKey(gateway.persist(field.metaType(), ref.content()));
                persisted++;
            }
        }
        return persisted;
    }

    /**
     * 为新版本复制脚本：每个槽位换成一个新 key 的引用。
     * <p>
     * 复制依据是脚本正文 —— 业务对象只持 key 时，正文从脚本仓储按 key 取回；之后写入新行并替换槽位引用。
     * key 为空（本次新增、还没落库）的槽位跳过，交给 {@link #persist(Object)} 处理。
     *
     * @param root 对象图根节点（版本或流程对象）
     * @return 本次复制的脚本数量
     */
    public int copyForNewVersion(Object root) {
        List<FlowScriptRefField> fields = FlowScriptRefFieldScanner.getInstance().scan(root);
        assertNotShared(fields);

        int copied = 0;
        FlowScriptKeyGateway gateway = FlowScriptKeyGatewayContext.getInstance().gateway();
        for (FlowScriptRefField field : fields) {
            ScriptKeyRef ref = field.ref();
            if (ref.key() == null) {
                continue;
            }
            String content = ref.content();
            if (content == null || content.isBlank()) {
                content = gateway.contentOf(ref.key());
            }
            if (content == null || content.isBlank()) {
                throw FlowStateException.scriptNotFound(ref.key());
            }
            field.write(ScriptKeyRef.of(gateway.persist(field.metaType(), content), null));
            copied++;
        }
        return copied;
    }

    private void assertNotShared(List<FlowScriptRefField> fields) {
        Set<ScriptKeyRef> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (FlowScriptRefField field : fields) {
            if (!visited.add(field.ref())) {
                throw FlowStateException.scriptRefShared(field.describe());
            }
        }
    }
}
