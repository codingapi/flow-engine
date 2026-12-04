package com.codingapi.flow.script.ref;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 扫描流程对象图中全部 {@link FlowScriptRef} 字段。framework 自有实现，不依赖脚本引擎的注解扫描器。
 */
public final class ScriptRefScanner {

    private ScriptRefScanner() {
    }

    public static ScriptRefFields scan(Object target) {
        return scanAll(List.of(target));
    }

    public static ScriptRefFields scanAll(Collection<?> targets) {
        ScriptRefFields fields = new ScriptRefFields();
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object target : targets) {
            visit(target, visited, fields);
        }
        return fields;
    }

    private static void visit(Object value, Set<Object> visited, ScriptRefFields out) {
        if (value == null || value instanceof String || value instanceof Number
                || value instanceof Boolean || value instanceof Character
                || value instanceof Enum<?> || value instanceof Class<?>) {
            return;
        }
        if (visited.contains(value)) {
            return;
        }
        if (value instanceof Map<?, ?> map) {
            visited.add(value);
            for (Object child : map.values()) {
                visit(child, visited, out);
            }
            return;
        }
        if (value instanceof Iterable<?> iterable) {
            visited.add(value);
            for (Object child : iterable) {
                visit(child, visited, out);
            }
            return;
        }
        Class<?> type = value.getClass();
        if (type.isArray()) {
            visited.add(value);
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                visit(java.lang.reflect.Array.get(value, i), visited, out);
            }
            return;
        }
        String typeName = type.getName();
        if (typeName.startsWith("java.") || typeName.startsWith("javax.")
                || typeName.startsWith("jdk.") || typeName.startsWith("sun.")) {
            return;
        }
        visited.add(value);
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    if (field.isAnnotationPresent(FlowScriptRef.class)) {
                        out.add(value, field);
                        continue;
                    }
                    Object child = field.get(value);
                    if (child != null) {
                        visit(child, visited, out);
                    }
                } catch (RuntimeException | IllegalAccessException ignored) {
                    // 不可访问的字段（JDK 内部类等）不参与脚本引用扫描
                }
            }
        }
    }
}
