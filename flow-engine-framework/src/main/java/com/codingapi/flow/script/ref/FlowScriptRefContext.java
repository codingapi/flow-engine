package com.codingapi.flow.script.ref;

import com.codingapi.flow.exception.FlowStateException;
import com.codingapi.script.domain.ScriptKeyRef;
import lombok.Getter;

/**
 * 脚本引用的 JSON 边界。
 * <p>
 * 流程定义的 JSON 里只存 key，业务对象里只存 {@link ScriptKeyRef}，两者的换算全部收敛在这里：
 * 序列化写 key、反序列化还原引用、导出时把 key 展开成正文。散落到各个 {@code toMap/fromMap}
 * 只会让「key 与正文」的判定规则各写一遍，任何一处漏判都会把正文当 key 存进库里。
 */
public class FlowScriptRefContext {

    @Getter
    private final static FlowScriptRefContext instance = new FlowScriptRefContext();

    /**
     * 反序列化：JSON 里的字符串还原成脚本引用。
     * <p>
     * 存量定义里可能同时存在 key 与历史内联正文（旧设计器直接写正文），因此必须判定：
     * 看起来像脚本正文的按「未持久化脚本」处理（由批量持久化分配 key），其余一律按 key 引用还原。
     *
     * @param metaType 槽位类型
     * @param raw      JSON 里的原始字符串
     * @return 脚本引用，空值返回 null
     */
    public ScriptKeyRef fromJson(String metaType, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (looksLikeInlineScript(raw)) {
            return ScriptKeyRef.of(raw);
        }
        return ScriptKeyRef.of(raw, null);
    }

    /**
     * 序列化：脚本引用写成 key。
     * <p>
     * key 为空说明脚本还没落库，此时写 null 会让脚本在下次加载时彻底消失，因此直接失败。
     *
     * @param ref   脚本引用
     * @param owner 槽位定位信息，仅用于异常
     * @return 脚本 key，引用为 null 时返回 null
     */
    public String toJson(ScriptKeyRef ref, String owner) {
        if (ref == null) {
            return null;
        }
        String key = ref.key();
        if (key == null || key.isBlank()) {
            throw FlowStateException.scriptNotPersisted(owner);
        }
        return key;
    }

    /**
     * 导出：把引用展开成正文，供跨环境导入使用。
     *
     * @param ref 脚本引用
     * @return 脚本正文，引用为 null 时返回 null
     */
    public String exportValue(ScriptKeyRef ref) {
        if (ref == null) {
            return null;
        }
        if (ref.content() != null && !ref.content().isBlank()) {
            return ref.content();
        }
        String content = FlowScriptKeyGatewayContext.getInstance().gateway().contentOf(ref.key());
        if (content == null || content.isBlank()) {
            throw FlowStateException.scriptNotFound(ref.key());
        }
        return content;
    }

    /**
     * 判定字符串是「脚本正文」而不是「脚本 key」。
     * <p>
     * key 由 {@code FlowIDGeneratorGateway#generateFlowScriptKey} 生成，固定 18 位字母数字，
     * 不含空白、换行与符号；脚本正文则必然包含换行、空格或 {@code { } ( ) ; =} 之一。
     * 历史数据里的单行极简脚本（如 {@code true}）无法与 key 区分，这里按 key 处理，
     * 与旧实现 {@code looksLikeInlineScript} 的口径保持一致。
     *
     * @param value 待判定字符串
     * @return true 表示是脚本正文
     */
    public boolean looksLikeInlineScript(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        if (value.contains("\n") || value.contains("\r") || value.contains("def ")) {
            return true;
        }
        for (char c : new char[]{'{', '}', '(', ')', ';', '=', '<', '>', ' ', '\t'}) {
            if (value.indexOf(c) >= 0) {
                return true;
            }
        }
        return false;
    }
}
