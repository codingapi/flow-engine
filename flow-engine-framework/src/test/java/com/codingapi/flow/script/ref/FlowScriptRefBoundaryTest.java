package com.codingapi.flow.script.ref;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.node.nodes.ConditionBranchNode;
import com.codingapi.flow.script.node.ConditionScript;
import com.codingapi.flow.transfer.WorkflowGroovyScriptTransferService;
import com.codingapi.script.domain.ScriptKeyRef;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 脚本引用（ScriptKeyRef）与流程定义 JSON 之间的边界契约。
 * <p>
 * 覆盖四件事：JSON 里只写 key、读回来是引用而不是把 key 当正文、实例对象批量持久化能回填 key、
 * 版本复制与导入导出不会让 key 漂移或丢正文。
 */
class FlowScriptRefBoundaryTest {

    private static final String CONDITION_CONTENT = "def run(request){return request.getFormData('days') <= 3}";

    private FlowScriptRefContext context() {
        return FlowScriptRefContext.getInstance();
    }

    private ConditionBranchNode node(String id, String scriptKey) {
        return ConditionBranchNode.builder()
                .id(id)
                .name("条件分支")
                .conditionScript(scriptKey)
                .build();
    }

    @Test
    void should_write_key_only_when_serializing() {
        // given：已经落库的脚本（key 非空）
        ConditionBranchNode node = node("branch-1", CONDITION_CONTENT);
        FlowScriptBatchPersister.getInstance().persist(node);
        String key = node.getConditionScript().getScript().key();

        // when
        Map<String, Object> map = node.toMap();

        // then：定义里只有 key，不出现正文
        assertEquals(key, map.get("script"));
    }

    @Test
    void should_restore_key_reference_without_treating_key_as_content() {
        // given
        ConditionBranchNode node = node("branch-1", CONDITION_CONTENT);
        FlowScriptBatchPersister.getInstance().persist(node);
        String key = node.getConditionScript().getScript().key();

        // when
        ConditionBranchNode restored = ConditionBranchNode.formMap(node.toMap());

        // then：还原成引用（只有 key），不能写成 new ScriptKeyRef(content = key)
        ScriptKeyRef ref = restored.getConditionScript().getScript();
        assertNotNull(ref);
        assertEquals(key, ref.key());
        assertNull(ref.content(), "key 不能当正文塞进引用，否则保存时会再分配一个 key");
    }

    @Test
    void should_treat_inline_content_as_unpersisted_script() {
        // given：旧设计器把脚本正文直接写在字段里
        ScriptKeyRef ref = context().fromJson(FlowScriptTypes.CONDITION, CONDITION_CONTENT);

        // then：识别为「有正文、没 key」，由批量持久化负责分配 key
        assertNotNull(ref);
        assertNull(ref.key());
        assertEquals(CONDITION_CONTENT, ref.content());
    }

    @Test
    void should_fail_fast_when_serializing_unpersisted_script() {
        // given：正文还没落库
        ConditionBranchNode node = node("branch-1", "not-a-key");
        ConditionScript unpersisted = new ConditionScript(ScriptKeyRef.of(CONDITION_CONTENT));
        node.setConditionScript(unpersisted);

        // then：写 null 进 JSON 会让脚本静默消失，因此直接失败
        assertThrows(FlowStateException.class, node::toMap);
    }

    @Test
    void should_assign_key_when_batch_persisting_instance() {
        // given
        ConditionBranchNode node = node("branch-1", CONDITION_CONTENT);

        // when
        int persisted = FlowScriptBatchPersister.getInstance().persist(node);

        // then
        assertEquals(1, persisted);
        String key = node.getConditionScript().getScript().key();
        assertNotNull(key);
        assertEquals(CONDITION_CONTENT,
                FlowScriptKeyGatewayContext.getInstance().gateway().contentOf(key));
    }

    @Test
    void should_not_assign_key_twice_when_persisting_same_instance_again() {
        // given
        ConditionBranchNode node = node("branch-1", CONDITION_CONTENT);
        FlowScriptBatchPersister.getInstance().persist(node);
        String key = node.getConditionScript().getScript().key();

        // when：同一实例再持久化一次
        int persisted = FlowScriptBatchPersister.getInstance().persist(node);

        // then：不再分配新 key（幂等），否则每次保存都会多出一行脚本
        assertEquals(0, persisted);
        assertEquals(key, node.getConditionScript().getScript().key());
    }

    @Test
    void should_copy_to_new_key_when_creating_new_version() {
        // given：旧版本引用已落库
        ConditionBranchNode node = node("branch-1", CONDITION_CONTENT);
        FlowScriptBatchPersister.getInstance().persist(node);
        String oldKey = node.getConditionScript().getScript().key();

        // when
        int copied = FlowScriptBatchPersister.getInstance().copyForNewVersion(node);

        // then：新版本拿到新 key，旧 key 仍可读到正文（互不影响）
        assertEquals(1, copied);
        String newKey = node.getConditionScript().getScript().key();
        assertNotEquals(oldKey, newKey);
        assertEquals(CONDITION_CONTENT,
                FlowScriptKeyGatewayContext.getInstance().gateway().contentOf(oldKey));
        assertEquals(CONDITION_CONTENT,
                FlowScriptKeyGatewayContext.getInstance().gateway().contentOf(newKey));
    }

    @Test
    void should_reject_shared_reference_between_slots() {
        // given：两个槽位各自包装，但共用同一个 ScriptKeyRef 实例
        ScriptKeyRef sharedRef = ScriptKeyRef.of(CONDITION_CONTENT);
        ConditionBranchNode first = node("branch-1", CONDITION_CONTENT);
        ConditionBranchNode second = node("branch-2", CONDITION_CONTENT);
        first.setConditionScript(new ConditionScript(sharedRef));
        second.setConditionScript(new ConditionScript(sharedRef));

        // then：共享会导致一次 bindKey 把所有槽位串成同一个 key，必须报错
        assertThrows(FlowStateException.class,
                () -> FlowScriptBatchPersister.getInstance().persist(List.of(first, second)));
    }

    @Test
    void should_export_content_and_rebuild_with_new_key() {
        // given
        ConditionBranchNode node = node("branch-1", CONDITION_CONTENT);
        FlowScriptBatchPersister.getInstance().persist(node);
        String oldKey = node.getConditionScript().getScript().key();
        WorkflowGroovyScriptTransferService transfer = new WorkflowGroovyScriptTransferService();

        // when：导出展开成正文
        Map<String, String> exported = transfer.exportScripts(List.of(node));

        // then
        assertEquals(CONDITION_CONTENT, exported.get(oldKey));

        // when：导入重建 key
        Map<String, String> mapping = transfer.rebuildScripts(List.of(node), exported);

        // then：定义里的 key 换成新 key，正文仍可读
        String newKey = node.getConditionScript().getScript().key();
        assertEquals(mapping.get(oldKey), newKey);
        assertNotEquals(oldKey, newKey);
        assertEquals(CONDITION_CONTENT,
                FlowScriptKeyGatewayContext.getInstance().gateway().contentOf(newKey));
    }
}
