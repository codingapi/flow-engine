package com.codingapi.flow.script.ref;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * 一次对象图扫描得到的全部脚本引用字段，支持读取引用与回写新引用。
 */
public class ScriptRefFields {

    private final List<Ref> refs = new ArrayList<>();

    void add(Object owner, Field field) {
        refs.add(new Ref(owner, field));
    }

    public boolean isEmpty() {
        return refs.isEmpty();
    }

    /** 按字段顺序返回全部引用（不去重，保持「每个字段独立持有引用」的既有语义）。 */
    public List<String> values() {
        List<String> values = new ArrayList<>();
        for (Ref ref : refs) {
            String value = ref.get();
            if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    /** 引用 -> 字段所属对象类型标签，供导入时按脚本类型重建。 */
    public Map<String, String> types() {
        Map<String, String> types = new LinkedHashMap<>();
        for (Ref ref : refs) {
            String value = ref.get();
            if (value != null) {
                types.putIfAbsent(value, ref.owner.getClass().getSimpleName());
            }
        }
        return types;
    }

    /** 用映射结果回写字段，返回旧引用到新引用的映射。 */
    public Map<String, String> update(UnaryOperator<String> mapper) {
        Map<String, String> mapping = new LinkedHashMap<>();
        for (Ref ref : refs) {
            String oldValue = ref.get();
            if (oldValue == null) {
                continue;
            }
            String newValue = mapper.apply(oldValue);
            if (!Objects.equals(oldValue, newValue)) {
                ref.set(newValue);
                mapping.put(oldValue, newValue);
            }
        }
        return mapping;
    }

    private static class Ref {

        private final Object owner;
        private final Field field;

        Ref(Object owner, Field field) {
            this.owner = owner;
            this.field = field;
        }

        String get() {
            try {
                field.setAccessible(true);
                return (String) field.get(owner);
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("读取脚本引用字段失败：" + field.getName(), exception);
            }
        }

        void set(String value) {
            try {
                field.setAccessible(true);
                field.set(owner, value);
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("回写脚本引用字段失败：" + field.getName(), exception);
            }
        }
    }
}
