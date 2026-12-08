package com.codingapi.flow.script.ref;

import com.codingapi.script.annotation.GroovyScript;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 流程对象图的脚本槽位扫描器（只认 REF 字段，且保留 owner 以便写回）。
 * <p>
 * 框架只依赖脚本 annotation 与自有 {@link FlowScriptRef} 契约：本类直接读取
 * {@link GroovyScript} 的 type 与 mode，不依赖脚本库的扫描器/执行/存储实现。
 * <p>
 * 不按引用去重：同一 {@code FlowScriptRef} 出现在多个槽位时会得到多个槽位，
 * 由 {@link FlowScriptRefs} 显式拒绝共享（共享会导致一次 key 回填串掉多个槽位）。
 */
public final class FlowScriptRefScanner {

    private static final int MAX_DEPTH = 32;

    private static final String[] SKIPPED_PACKAGES = {
            "java.", "javax.", "jakarta.", "jdk.", "sun.", "com.sun.",
            "org.springframework.", "org.apache.groovy.", "groovy.",
            "org.slf4j.", "com.alibaba.", "com.fasterxml."
    };

    private static final String[] LAZY_MARKERS = {
            "$HibernateProxy", "org.hibernate.", "org.eclipse.persistence."
    };

    private FlowScriptRefScanner() {
    }

    /**
     * 扫描对象图上的全部 REF 槽位（含值为 null 的槽位）。
     *
     * @param root 对象图根节点
     * @return 槽位列表
     */
    public static List<Slot> scan(Object root) {
        List<Slot> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        visit(root, 0, visited, result);
        return result;
    }

    private static void visit(Object target, int depth, Set<Object> visited, List<Slot> result) {
        if (target == null || depth > MAX_DEPTH) {
            return;
        }
        if (!visited.add(target)) {
            return;
        }
        if (target instanceof Iterable<?> iterable) {
            iterable.forEach(child -> visit(child, depth + 1, visited, result));
            return;
        }
        if (target instanceof Map<?, ?> map) {
            map.values().forEach(child -> visit(child, depth + 1, visited, result));
            return;
        }
        if (target.getClass().isArray()) {
            if (target instanceof Object[] array) {
                for (Object child : array) {
                    visit(child, depth + 1, visited, result);
                }
            }
            return;
        }
        if (!isTraversable(target.getClass())) {
            return;
        }
        collectFields(target, depth, visited, result);
    }

    private static void collectFields(Object target, int depth, Set<Object> visited, List<Slot> result) {
        for (Class<?> type = target.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (skip(field)) {
                    continue;
                }
                if (!isScriptField(field)) {
                    visit(readValue(field, target), depth + 1, visited, result);
                    continue;
                }
                Object value = readValue(field, target);
                FlowScriptRef ref = value instanceof FlowScriptRef scriptRef ? scriptRef : null;
                result.add(new Slot(target, field, metaType(field), ref));
            }
        }
    }

    private static boolean isScriptField(Field field) {
        GroovyScript annotation = field.getAnnotation(GroovyScript.class);
        if (field.getType() == FlowScriptRef.class) {
            if (annotation != null && annotation.mode() != com.codingapi.script.annotation.ScriptMode.REF) {
                throw new IllegalStateException("Flow script field must declare mode = REF: "
                        + field.getDeclaringClass().getName() + "#" + field.getName());
            }
            return true;
        }
        if (annotation != null) {
            throw new IllegalStateException("Flow script fields must be FlowScriptRef: "
                    + field.getDeclaringClass().getName() + "#" + field.getName()
                    + " (" + field.getType().getName() + ")");
        }
        return false;
    }

    private static String metaType(Field field) {
        GroovyScript annotation = field.getAnnotation(GroovyScript.class);
        if (annotation == null || annotation.type().isBlank()) {
            return null;
        }
        return annotation.type();
    }

    private static Object readValue(Field field, Object target) {
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static boolean skip(Field field) {
        int modifiers = field.getModifiers();
        return Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic();
    }

    private static boolean isTraversable(Class<?> type) {
        if (type.isEnum() || type.isPrimitive()) {
            return false;
        }
        String name = type.getName();
        for (String marker : LAZY_MARKERS) {
            if (name.contains(marker)) {
                return false;
            }
        }
        for (String skipped : SKIPPED_PACKAGES) {
            if (name.startsWith(skipped)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 一个可写脚本槽位。
     */
    public static final class Slot {

        private final Object owner;

        private final Field field;

        private final String metaType;

        private FlowScriptRef ref;

        private Slot(Object owner, Field field, String metaType, FlowScriptRef ref) {
            this.owner = owner;
            this.field = field;
            this.metaType = metaType;
            this.ref = ref;
        }

        public String metaType() {
            return this.metaType;
        }

        public FlowScriptRef ref() {
            return this.ref;
        }

        public Object owner() {
            return this.owner;
        }

        /**
         * 用新的脚本引用替换当前槽位（版本复制、导入重建）。
         *
         * @param newRef 新的脚本引用
         */
        public void write(FlowScriptRef newRef) {
            try {
                this.field.setAccessible(true);
                this.field.set(this.owner, newRef);
                this.ref = newRef;
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new IllegalStateException("Failed to write workflow script slot: " + describe(), e);
            }
        }

        public String describe() {
            return this.owner.getClass().getSimpleName() + "#" + this.field.getName();
        }
    }
}
