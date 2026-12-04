package com.codingapi.flow.gateway;

import java.util.Collection;
import java.util.Map;

/**
 * 脚本引用解析端口：把流程定义中的引用转换为可编辑、可导出的脚本文本。
 */
public interface IScriptResolver {

    String resolve(String ref);

    /**
     * 生成运行时快照（引用 -> 正文）。实现可返回空 Map 表示流程定义已自固化脚本正文。
     */
    Map<String, String> snapshot(Collection<String> refs);

    /**
     * 导出脚本正文（引用 -> 正文）。
     */
    Map<String, String> export(Collection<String> refs);
}
