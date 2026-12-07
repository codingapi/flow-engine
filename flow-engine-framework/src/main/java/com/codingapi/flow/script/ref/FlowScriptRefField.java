package com.codingapi.flow.script.ref;

import com.codingapi.script.domain.ScriptKeyRef;

import java.lang.reflect.Field;

/**
 * 一个脚本槽位：引用所在的对象（owner）、字段、槽位类型与当前值。
 * <p>
 * 框架的 {@code ScriptRefField} 只读，不返回 owner，无法完成「替换引用」（版本复制必须换实例，
 * 因为 {@code ScriptKeyRef#bindKey} 只允许 null → 值，不能从一个 key 改成另一个 key）。
 * 因此 flow 侧保留一个可写的槽位描述：读用于批量持久化与导出，写用于版本复制与导入重建。
 */
public final class FlowScriptRefField {

    private final Object owner;

    private final Field field;

    private final String metaType;

    private final ScriptKeyRef ref;

    public FlowScriptRefField(Object owner, Field field, String metaType, ScriptKeyRef ref) {
        this.owner = owner;
        this.field = field;
        this.metaType = metaType;
        this.ref = ref;
    }

    public ScriptKeyRef ref() {
        return this.ref;
    }

    public String metaType() {
        return this.metaType;
    }

    /**
     * 用新的脚本引用替换当前槽位（版本复制、导入重建使用）。
     *
     * @param newRef 新的脚本引用
     */
    public void write(ScriptKeyRef newRef) {
        try {
            this.field.setAccessible(true);
            this.field.set(this.owner, newRef);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("脚本槽位写入失败: " + describe(), e);
        }
    }

    /**
     * 槽位定位信息，用于异常与日志
     */
    public String describe() {
        return this.owner.getClass().getSimpleName() + "#" + this.field.getName();
    }
}
