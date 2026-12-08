package com.codingapi.flow.script.gateway;

import com.codingapi.flow.script.ref.FlowScriptRef;

import java.util.Objects;

/**
 * 待保存的脚本记录（metaType + ref）。
 *
 * @param metaType 脚本类型
 * @param ref      脚本引用
 */
public record FlowScriptRecord(String metaType, FlowScriptRef ref) {

    public FlowScriptRecord {
        Objects.requireNonNull(ref, "Flow script ref cannot be null");
    }
}
