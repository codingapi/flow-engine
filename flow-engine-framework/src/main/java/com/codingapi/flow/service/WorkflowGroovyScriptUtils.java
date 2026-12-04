package com.codingapi.flow.service;

import com.codingapi.flow.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.gateway.IScriptEditor;
import com.codingapi.flow.javscript.NodeViewJavaScript;
import com.codingapi.flow.javscript.NodeViewJavaScriptCacheContext;
import com.codingapi.flow.javscript.NodeViewScriptAnnotationScannerUtils;
import com.codingapi.flow.javscript.NodeViewScriptFieldResult;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.script.ref.ScriptRefFields;
import com.codingapi.flow.script.ref.ScriptRefScanner;

import java.util.List;

/**
 * 流程定义的脚本引用生命周期编排。
 * <p>
 * Groovy 侧的保存 / 版本隔离 / 删除全部委托 {@link IScriptEditor}；framework 只负责
 * 扫描自有 {@code @FlowScriptRef} 字段并回写新引用。节点视图 JS 仍走自有的缓存实现。
 */
public class WorkflowGroovyScriptUtils {

    private static IScriptEditor editor() {
        return FlowScriptGatewayContext.getInstance().editor();
    }

    private static void saveGroovyScripts(Object target) {
        if (target != null) {
            ScriptRefFields fields = ScriptRefScanner.scan(target);
            if (!fields.isEmpty()) {
                editor().onSave(fields.values());
            }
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
            ScriptRefFields fields = ScriptRefScanner.scan(target);
            if (!fields.isEmpty()) {
                editor().onDelete(fields.values());
            }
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
            ScriptRefFields fields = ScriptRefScanner.scan(target);
            fields.update(editor()::onVersionCopy);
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

    /** 同步保存脚本对象。 */
    public static void saveScripts(Object target) {
        saveGroovyScripts(target);
        saveJavascriptScripts(target);
    }

    /** 同步删除脚本数据。 */
    public static void deleteScripts(Object target) {
        deleteGroovyScripts(target);
        deleteJavaScripts(target);
    }

    /** 版本隔离：替换脚本数据引用。 */
    public static void resetScripts(Object target) {
        resetGroovyScripts(target);
        resetJavaScripts(target);
    }
}
