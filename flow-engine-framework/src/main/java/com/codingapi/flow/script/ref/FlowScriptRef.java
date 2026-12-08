package com.codingapi.flow.script.ref;

import java.util.Objects;

/**
 * 流程脚本引用值对象（框架自有契约）。
 * <p>
 * 设计约束与上游 {@code FlowScriptRef} 一致：
 * <ol>
 *     <li>正文不可变，修改正文用 {@link #change(String)} 返回新实例；</li>
 *     <li>key 只允许持久化层由 null 单向回填，且幂等；</li>
 *     <li>业务代码只接触 {@link #content()}，key 由 Gateway 维护。</li>
 * </ol>
 * 放在 flow-engine-framework 内，保证领域层不依赖脚本库的执行/存储模块。
 */
public final class FlowScriptRef {

    private final String content;

    private String key;

    private FlowScriptRef(String content, String key) {
        this.content = content;
        this.key = key;
    }

    /**
     * 新建脚本（key 为空，落库时生成）
     *
     * @param content 脚本正文
     * @return 脚本引用
     */
    public static FlowScriptRef of(String content) {
        return new FlowScriptRef(content, null);
    }

    /**
     * 从库中还原脚本（key 已存在）
     *
     * @param key     脚本 key
     * @param content 脚本正文
     * @return 脚本引用
     */
    public static FlowScriptRef of(String key, String content) {
        return new FlowScriptRef(content, key);
    }

    /**
     * 保留 key 替换正文
     *
     * @param content 新的脚本正文
     * @return 新的脚本引用
     */
    public FlowScriptRef change(String content) {
        return new FlowScriptRef(content, this.key);
    }

    /**
     * 是否为新建脚本（尚未落库）
     */
    public boolean isNew() {
        return this.key == null;
    }

    /**
     * 回填 key，只允许 null → 值，且必须一致（幂等）
     *
     * @param key 脚本 key
     */
    public void bindKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Flow script key cannot be empty");
        }
        if (this.key != null && !this.key.equals(key)) {
            throw new IllegalStateException("Flow script key already bound: current=" + this.key + ", target=" + key);
        }
        this.key = key;
    }

    public String content() {
        return this.content;
    }

    public String key() {
        return this.key;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FlowScriptRef that)) {
            return false;
        }
        return Objects.equals(content, that.content) && Objects.equals(key, that.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(content, key);
    }

    @Override
    public String toString() {
        return "FlowScriptRef{key='" + key + "', content.length=" + (content == null ? 0 : content.length()) + "}";
    }
}
