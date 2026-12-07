package com.codingapi.flow.script.ref;

import com.codingapi.script.annotation.GroovyScript;
import com.codingapi.script.domain.ScriptKeyRef;
import lombok.Getter;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 对象图上的脚本槽位扫描器（只认 {@code ScriptKeyRef} 字段）。
 * <p>
 * 与框架 {@code ScriptRefFieldScanner} 的差别只有两点，都是为了「写」：
 * 返回 owner 以便替换字段值；不按引用去重，让「同一个 {@code ScriptKeyRef} 被多个槽位共享」
 * 能被批量持久化发现并报错（共享会导致一次 bindKey 把所有槽位串成同一个 key）。
 */
public class FlowScriptRefFieldScanner {

    /**
     * 流程定义对象图的最大深度，超出视为非脚本结构（避免恶意/异常结构导致栈溢出）
     */
    private static final int MAX_DEPTH = 8;

    @Getter
    private final static FlowScriptRefFieldScanner instance = new FlowScriptRefFieldScanner();

    private FlowScriptRefFieldScanner() {
    }

    /**
     * 深度扫描对象图，返回其中所有的脚本槽位。
     *
     * @param root 对象图根节点
     * @return 脚本槽位列表，不含 null 引用
     */
    public List<FlowScriptRefField> scan(Object root) {
        List<FlowScriptRefField> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        Set<Object> visitedNodes = Collections.newSetFromMap(new IdentityHashMap<>());
        visit(root, 0, visitedNodes, result);
        return result;
    }

    private static void visit(Object target, int depth, Set<Object> visitedNodes, List<FlowScriptRefField> result) {
        if (target == null || depth > MAX_DEPTH) {
            return;
        }
        if (!visitedNodes.add(target)) {
            return;
        }
        if (target instanceof Iterable<?> iterable) {
            iterable.forEach(child -> visit(child, depth + 1, visitedNodes, result));
            return;
        }
        if (target instanceof Map<?, ?> map) {
            map.values().forEach(child -> visit(child, depth + 1, visitedNodes, result));
            return;
        }
        if (target.getClass().isArray()) {
            if (target instanceof Object[] array) {
                for (Object child : array) {
                    visit(child, depth + 1, visitedNodes, result);
                }
            }
            return;
        }
        if (!isTraversable(target.getClass())) {
            return;
        }
        collectFields(target, depth, visitedNodes, result);
    }

    private static void collectFields(Object target, int depth, Set<Object> visitedNodes, List<FlowScriptRefField> result) {
        for (Class<?> type = target.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (skip(field)) {
                    continue;
                }
                if (field.getType() == ScriptKeyRef.class) {
                    Object value = readValue(field, target);
                    if (value instanceof ScriptKeyRef ref) {
                        result.add(new FlowScriptRefField(target, field, metaType(field), ref));
                    }
                    continue;
                }
                visit(readValue(field, target), depth + 1, visitedNodes, result);
            }
        }
    }

    private static Object readValue(Field field, Object target) {
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static String metaType(Field field) {
        GroovyScript annotation = field.getAnnotation(GroovyScript.class);
        if (annotation == null || annotation.type().isBlank()) {
            return null;
        }
        return annotation.type();
    }

    private static boolean skip(Field field) {
        int modifiers = field.getModifiers();
        return Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic();
    }

    /**
     * 只遍历业务对象：JDK 与三方库内部结构既不含脚本槽位，深挖还可能触发模块访问限制
     */
    private static boolean isTraversable(Class<?> type) {
        String name = type.getName();
        return !(name.startsWith("java.")
                || name.startsWith("javax.")
                || name.startsWith("jdk.")
                || name.startsWith("sun.")
                || name.startsWith("com.alibaba.")
                || name.startsWith("com.fasterxml."));
    }
}
