package com.codingapi.flow.script.ref;

import com.codingapi.flow.cache.FlowRuntimeScriptLocalCache;
import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.flow.context.FlowScriptGatewayContext;
import com.codingapi.flow.script.ref.FlowScriptRef;
import lombok.Getter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 流程定义 JSON 的脚本边界（key 与 ref 的唯一换算入口）。
 * <p>
 * 两种视图：
 * <ul>
 *     <li>{@link View#KEY}：持久化视图。节点/策略/动作的 {@code script} 字段只写 key，
 *     用于 {@code t_flow_workflow} / {@code t_flow_workflow_version} / 运行时快照 JSON；</li>
 *     <li>{@link View#REF}：设计/传输视图。{@code script} 写成 {@code {key, content}}，
 *     用于设计器加载、新建流程/节点、导入导出等需要正文的场景。</li>
 * </ul>
 * 视图是线程级的：设计器 API 在调用序列化前用 {@link #withRef(Supplier)} 包裹，
 * 持久化路径保持默认 KEY。禁止把同一个 {@code toMap()} 的产物同时用于两种用途。
 * <p>
 * 反序列化与视图无关：字符串按「key 或历史内联正文」判定，Map 按 {@code {key, content}} 还原；
 * 已有 key 但缺正文时，通过内容解析器（运行时快照 → 脚本表；导入时优先文件里的 {@code groovyScripts}）
 * 补齐，缺正文直接 fail-fast，禁止把空正文写回脚本行。
 */
public class FlowScriptJsonContext {

    /**
     * JSON 视图
     */
    public enum View {
        /**
         * 只写 key（持久化）
         */
        KEY,
        /**
         * 写 {key, content}（设计器 / 传输）
         */
        REF
    }

    @Getter
    private final static FlowScriptJsonContext instance = new FlowScriptJsonContext();

    private final ThreadLocal<View> view = ThreadLocal.withInitial(() -> View.KEY);

    /**
     * 导入/运行时使用的内容覆盖表：key → content
     */
    private final ThreadLocal<Map<String, String>> contents = new ThreadLocal<>();

    private FlowScriptJsonContext() {
    }

    /**
     * 在 REF 视图下执行
     *
     * @param action 序列化动作
     * @param <T>    返回类型
     * @return 动作结果
     */
    public <T> T withRef(Supplier<T> action) {
        View previous = this.view.get();
        this.view.set(View.REF);
        try {
            return action.get();
        } finally {
            this.view.set(previous);
        }
    }

    /**
     * 在指定内容表下执行（导入、运行时快照）。
     *
     * @param contents key → content，为 null 表示不覆盖
     * @param action   解析动作
     * @param <T>      返回类型
     * @return 动作结果
     */
    public <T> T withContents(Map<String, String> contents, Supplier<T> action) {
        Map<String, String> previous = this.contents.get();
        if (contents != null) {
            this.contents.set(contents);
        } else {
            this.contents.remove();
        }
        try {
            return action.get();
        } finally {
            if (previous != null) {
                this.contents.set(previous);
            } else {
                this.contents.remove();
            }
        }
    }

    /**
     * 当前视图
     */
    public View view() {
        return this.view.get();
    }

    /**
     * 脚本引用 → JSON 字段值。
     *
     * @param ref   脚本引用
     * @param owner 槽位定位信息（异常用）
     * @return KEY 视图返回 key；REF 视图返回 {key, content}；ref 为 null 返回 null
     */
    public Object toJsonValue(FlowScriptRef ref, String owner) {
        if (ref == null) {
            return null;
        }
        if (view() == View.KEY) {
            // 持久化边界只写 key；纯内存序列化（单测/结构对比）遇到尚未保存的脚本时
            // 回退写正文，避免新脚本在 round-trip 中丢失。真正的保存路径会先
            // FlowScriptRefs.save 生成 key，并由 assertAllPersisted 兜底。
            String key = ref.key();
            return key != null ? key : ref.content();
        }
        // REF 视图是设计器/传输视图：必须带正文。任何来源（实体转换器、旧 registry、
        // setScript(key)）产生的 key-only ref，在这里统一回填；缺失内容 fail-fast，
        // 避免前端拿不到正文、编辑区为空。
        String content = ref.content();
        if (content == null && ref.key() != null) {
            content = resolveContent(ref.key(), owner);
        }
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("key", ref.key());
        value.put("content", content);
        return value;
    }

    /**
     * JSON 字段值 → 脚本引用。
     *
     * @param metaType 槽位类型（日志/异常上下文，可为 null）
     * @param raw      JSON 值：字符串 key、历史内联正文或 {key, content}
     * @param owner    槽位定位信息（异常用）
     * @return 脚本引用；空值返回 null
     */
    public FlowScriptRef fromJson(String metaType, Object raw, String owner) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof FlowScriptRef ref) {
            return ref;
        }
        if (raw instanceof Map<?, ?> map) {
            String key = stringValue(map.get("key"));
            String content = stringValue(map.get("content"));
            if (key == null || key.isBlank()) {
                return content == null || content.isBlank() ? null : FlowScriptRef.of(content);
            }
            if (content != null && !content.isBlank()) {
                return FlowScriptRef.of(key, content);
            }
            String resolved = resolveContent(key, owner);
            return FlowScriptRef.of(key, resolved);
        }
        if (raw instanceof String value) {
            if (value.isBlank()) {
                return null;
            }
            if (looksLikeInlineScript(value)) {
                return FlowScriptRef.of(value);
            }
            return FlowScriptRef.of(value, resolveContent(value, owner));
        }
        throw new IllegalArgumentException("Unsupported workflow script value type: "
                + raw.getClass().getName() + ", slot=" + owner + ", metaType=" + metaType);
    }

    /**
     * 旧字符串入口（setScript(String) / 兼容构造器）的解析：
     * 正文直接包装为新脚本；裸字符串当作 key，但<b>不立即回查正文</b>，
     * 由保存（{@code FlowScriptRefs.save}）或执行阶段补齐/失败。
     * <p>
     * 与 {@link #fromJson(String, Object, String)} 的差别：后者用于流程定义 JSON，
     * key 缺正文时必须 fail-fast；这里用于代码里直接 set 一个 key 的兼容场景。
     *
     * @param metaType 槽位类型
     * @param value    正文或 key
     * @param owner    槽位定位信息
     * @return 脚本引用
     */
    public FlowScriptRef fromLegacyString(String metaType, String value, String owner) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (looksLikeInlineScript(value)) {
            return FlowScriptRef.of(value);
        }
        return FlowScriptRef.of(value, null);
    }

    /**
     * 按 key 解析正文：导入/快照覆盖表 → 运行时快照 → 脚本文档仓储。
     * <p>
     * 缺失时抛 {@link FlowStateException#scriptContentMissing(String, String)}，
     * 而不是返回空串 —— 空正文在保存时会覆盖脚本行。
     *
     * @param key   脚本 key
     * @param owner 槽位定位信息
     * @return 脚本正文
     */
    public String resolveContent(String key, String owner) {
        Map<String, String> overrides = this.contents.get();
        if (overrides != null && overrides.containsKey(key)) {
            String content = overrides.get(key);
            if (content != null && !content.isBlank()) {
                return content;
            }
        }
        String snapshot = FlowRuntimeScriptLocalCache.getInstance().get(key);
        if (snapshot != null && !snapshot.isBlank()) {
            return snapshot;
        }
        FlowScriptRef loaded = FlowScriptGatewayContext.getInstance().repository().load(key);
        if (loaded == null || loaded.content() == null || loaded.content().isBlank()) {
            throw FlowStateException.scriptContentMissing(key, owner);
        }
        return loaded.content();
    }

    /**
     * 判定字符串是「脚本正文」而不是「脚本 key」。
     * <p>
     * key 由 {@code FlowIDGeneratorGateway#generateFlowScriptKey} 生成，固定 18 位数字，
     * 不含空白、换行与符号；脚本正文则必然包含换行、空格或 {@code { } ( ) ; =} 之一。
     * 历史数据里的单行极简脚本（如 {@code true}）无法与 key 区分，按 key 处理，
     * 与旧实现 {@code looksLikeInlineScript} 的口径保持一致。
     *
     * @param value 待判定字符串
     * @return true 表示是脚本正文
     */
    public boolean looksLikeInlineScript(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        if (value.contains("\n") || value.contains("\r") || value.contains("def ")) {
            return true;
        }
        for (char c : new char[]{'{', '}', '(', ')', ';', '=', '<', '>', ' ', '\t'}) {
            if (value.indexOf(c) >= 0) {
                return true;
            }
        }
        return false;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
