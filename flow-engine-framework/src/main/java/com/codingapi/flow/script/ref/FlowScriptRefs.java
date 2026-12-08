package com.codingapi.flow.script.ref;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.script.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.gateway.FlowScriptRecord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 流程对象图的脚本生命周期入口（保存 / 版本复制 / 删除 / 快照）。
 * <p>
 * 与 {@link com.codingapi.flow.script.gateway.FlowScriptRepositoryGateway} 的分工：
 * <ul>
 *     <li>RepositoryGateway 负责「脚本记录 → t_script_key」的批量读写，实现在 infra-script；</li>
 *     <li>本类负责流程侧的三个前置条件：<b>已有 key 必须带正文</b>（否则保存会按空串覆盖）、
 *     <b>禁止同一 ref 实例跨槽位共享</b>、<b>新版本换新 key</b>。</li>
 * </ul>
 * 所有方法都使用调用方事务；流程定义的落库与脚本写入必须在同一事务内。
 */
public final class FlowScriptRefs {

    private FlowScriptRefs() {
    }

    /**
     * 保存对象图上的全部脚本：新脚本生成 key，已有脚本覆盖正文。
     * <p>
     * 写库前给「已有 key 但正文为空」的 ref 补正文（运行时快照 → 脚本表）。
     * 补不到直接失败，禁止把空正文写回脚本行。
     *
     * @param root 对象图根节点
     */
    public static void save(Object root) {
        List<FlowScriptRefScanner.Slot> slots = FlowScriptRefScanner.scan(root);
        assertNotShared(slots);
        for (FlowScriptRefScanner.Slot slot : slots) {
            FlowScriptRef ref = slot.ref();
            if (ref == null || ref.key() == null) {
                continue;
            }
            if (isBlank(ref.content())) {
                String content = FlowScriptJsonContext.getInstance().resolveContent(ref.key(), slot.describe());
                slot.write(FlowScriptRef.of(ref.key(), content));
            }
        }
        // 扫描器直接产出扁平化的脚本记录，不经过上游扫描器的对象图深度限制。
        List<FlowScriptRecord> records = new ArrayList<>();
        Map<String, String> keyContents = new LinkedHashMap<>();
        for (FlowScriptRefScanner.Slot slot : slots) {
            FlowScriptRef ref = slot.ref();
            if (ref == null) {
                continue;
            }
            if (ref.key() != null) {
                String previous = keyContents.putIfAbsent(ref.key(), ref.content());
                if (previous != null && !previous.equals(ref.content())) {
                    throw FlowStateException.scriptRefShared(slot.describe());
                }
            }
            records.add(new FlowScriptRecord(slot.metaType(), ref));
        }
        FlowScriptGatewayContext.getInstance().repository().saveAll(records);
    }

    /**
     * 为 KEY 视图物化草稿：把无 key 的脚本保存为 DRAFT 并回填 key。
     * <p>
     * 只用于 0.4.0 的旧前端兼容窗口（`scriptView=KEY`）：旧前端按 key 读取/保存脚本，
     * 新流程/新节点的默认脚本必须先有 key。REF 视图不调用本方法。
     *
     * @param root 对象图根节点
     * @return 物化的脚本数量
     */
    public static int materializeDrafts(Object root) {
        List<FlowScriptRefScanner.Slot> slots = FlowScriptRefScanner.scan(root);
        assertNotShared(slots);
        int count = 0;
        for (FlowScriptRefScanner.Slot slot : slots) {
            FlowScriptRef ref = slot.ref();
            if (ref == null || ref.key() != null) {
                continue;
            }
            FlowScriptRef saved = FlowScriptGatewayContext.getInstance().repository()
                    .saveDraft(slot.metaType(), ref);
            slot.write(saved);
            count++;
        }
        return count;
    }

    /**
     * 为新版本复制脚本：已有 key 的槽位换成「同正文、无 key」的新 ref，
     * 随后由 {@link #save(Object)} 生成新 key；旧版本继续引用旧 key。
     * <p>
     * 本次新增（key 为空）的槽位跳过复制，直接参与保存。
     *
     * @param root 对象图根节点
     * @return 复制的脚本数量
     */
    public static int copyForNewVersion(Object root) {
        List<FlowScriptRefScanner.Slot> slots = FlowScriptRefScanner.scan(root);
        assertNotShared(slots);
        int copied = 0;
        for (FlowScriptRefScanner.Slot slot : slots) {
            FlowScriptRef ref = slot.ref();
            if (ref == null || ref.key() == null) {
                continue;
            }
            String content = isBlank(ref.content())
                    ? FlowScriptJsonContext.getInstance().resolveContent(ref.key(), slot.describe())
                    : ref.content();
            slot.write(FlowScriptRef.of(content));
            copied++;
        }
        save(root);
        return copied;
    }

    /**
     * 删除对象图引用的全部脚本（key 为空/ref 为空自动跳过，重复 key 只删一次）。
     *
     * @param root 对象图根节点
     * @return 删除数量
     */
    public static int delete(Object root) {
        return FlowScriptGatewayContext.getInstance().repository().deleteByKeys(keys(root));
    }

    /**
     * 收集对象图的运行时快照（key → content）。
     * <p>
     * 已带正文的 ref 直接使用，正文缺失时从脚本表补齐；未保存（无 key）的脚本不进入快照。
     *
     * @param root 对象图根节点
     * @return key → content
     */
    public static Map<String, String> snapshot(Object root) {
        List<FlowScriptRefScanner.Slot> slots = FlowScriptRefScanner.scan(root);
        Map<String, String> scripts = new LinkedHashMap<>();
        for (FlowScriptRefScanner.Slot slot : slots) {
            FlowScriptRef ref = slot.ref();
            if (ref == null || ref.key() == null) {
                continue;
            }
            String content = isBlank(ref.content())
                    ? FlowScriptJsonContext.getInstance().resolveContent(ref.key(), slot.describe())
                    : ref.content();
            scripts.put(ref.key(), content);
        }
        return scripts;
    }

    /**
     * 持久化前断言：所有非空脚本引用都必须有 key。
     * <p>
     * 在 {@link #save(Object)} 之后调用；用于把「保存路径漏掉脚本落库」变成明确错误，
     * 而不是把 null key 写进流程定义。
     *
     * @param root 对象图根节点
     */
    public static void assertAllPersisted(Object root) {
        for (FlowScriptRefScanner.Slot slot : FlowScriptRefScanner.scan(root)) {
            FlowScriptRef ref = slot.ref();
            if (ref != null && (ref.key() == null || ref.key().isBlank())) {
                throw FlowStateException.scriptNotPersisted(slot.describe());
            }
        }
    }

    /**
     * 对象图上的脚本槽位数量（含尚未保存、正文在内存中的脚本）。
     *
     * @param root 对象图根节点
     * @return 槽位数量
     */
    public static int count(Object root) {
        return (int) FlowScriptRefScanner.scan(root).stream()
                .filter(slot -> slot.ref() != null)
                .count();
    }

    /**
     * 收集对象图引用的全部 key（去重、保持出现顺序）。
     *
     * @param root 对象图根节点
     * @return key 集合
     */
    public static Set<String> keys(Object root) {
        Set<String> keys = new LinkedHashSet<>();
        for (FlowScriptRefScanner.Slot slot : FlowScriptRefScanner.scan(root)) {
            FlowScriptRef ref = slot.ref();
            if (ref != null && ref.key() != null && !ref.key().isBlank()) {
                keys.add(ref.key());
            }
        }
        return keys;
    }

    private static void assertNotShared(List<FlowScriptRefScanner.Slot> slots) {
        Set<FlowScriptRef> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (FlowScriptRefScanner.Slot slot : slots) {
            FlowScriptRef ref = slot.ref();
            if (ref != null && !visited.add(ref)) {
                throw FlowStateException.scriptRefShared(slot.describe());
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
