package com.codingapi.flow.service;

import com.codingapi.flow.context.FlowScriptGatewayContext;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.javscript.NodeViewJavaScript;
import com.codingapi.flow.javscript.NodeViewJavaScriptCacheContext;
import com.codingapi.flow.javscript.NodeViewScriptAnnotationScannerUtils;
import com.codingapi.flow.javscript.NodeViewScriptFieldResult;
import com.codingapi.flow.script.ref.FlowScriptRefs;

import java.util.Collection;
import java.util.List;

/**
 * 流程设计对象的脚本生命周期工具。
 * <p>
 * Groovy 脚本已切换到 REF + t_script_key：保存/删除/版本复制统一走 {@link FlowScriptRefs}，
 * 不再有临时脚本与全局 GroovyScript 缓存。NodeView JavaScript 仍沿用旧的 key 机制。
 */
public class WorkflowGroovyScriptUtils {

    private static void saveGroovyScripts(Object target) {
        if (target != null) {
            FlowScriptRefs.save(target);
        }
    }

    private static void saveJavascriptScripts(Object target) {
        if (target != null) {
            List<String> keys = NodeViewScriptAnnotationScannerUtils.findNodeViewScriptFields(target).getKeys();
            for (String key : keys) {
                NodeViewJavaScript javaScript = NodeViewJavaScriptCacheContext.getInstance().get(key);
                if (javaScript != null) {
                    javaScript.save();
                }
            }
        }
    }

    public static void deleteGroovyScripts(Object target) {
        if (target != null) {
            FlowScriptRefs.delete(target);
        }
    }

    /**
     * 按 key 删除 Groovy 脚本行（孤儿清理、流程删除）。
     *
     * @param keys 脚本 key
     */
    public static void deleteGroovyScripts(Collection<String> keys) {
        if (keys != null && !keys.isEmpty()) {
            FlowScriptGatewayContext.getInstance().repository().deleteByKeys(keys);
        }
    }

    public static void deleteJavaScripts(Object target) {
        if (target != null) {
            List<String> keys = NodeViewScriptAnnotationScannerUtils.findNodeViewScriptFields(target).getKeys();
            for (String key : keys) {
                NodeViewJavaScriptCacheContext.getInstance().delete(key);
            }
        }
    }

    public static void resetGroovyScripts(Object target) {
        if (target != null) {
            FlowScriptRefs.copyForNewVersion(target);
        }
    }

    public static void resetJavaScripts(Object target) {
        if (target != null) {
            NodeViewScriptFieldResult result = NodeViewScriptAnnotationScannerUtils.findNodeViewScriptFields(target);
            result.update((key) -> {
                NodeViewJavaScript javaScript = NodeViewJavaScriptCacheContext.getInstance().get(key);
                if (javaScript != null) {
                    NodeViewJavaScript latestScript = javaScript.copy(FlowIDGeneratorGatewayContext.getInstance().generateViewCode());
                    latestScript.save();
                    return latestScript.getCode();
                }
                return key;
            });
        }
    }

    /**
     * 同步保存脚本对象
     *
     * @param target 目标对象
     */
    public static void saveScripts(Object target) {
        saveGroovyScripts(target);
        saveJavascriptScripts(target);
    }

    /**
     * 同步删除脚本数据
     *
     * @param target 目标对象
     */
    public static void deleteScripts(Object target) {
        deleteGroovyScripts(target);
        deleteJavaScripts(target);
    }

    /**
     * 替换脚本数据对象
     *
     * @param target 目标对象
     */
    public static void resetScripts(Object target) {
        resetGroovyScripts(target);
        resetJavaScripts(target);
    }
}
