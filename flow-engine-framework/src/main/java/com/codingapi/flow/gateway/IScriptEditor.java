package com.codingapi.flow.gateway;

import java.util.Collection;
import java.util.Map;

/**
 * 脚本引用写侧端口：管理流程定义中脚本引用的保存、版本隔离、删除与导入重建。
 * <p>
 * 实现自行决定引用形态：key 模式生成并持久化脚本 key，正文模式全部返回原值且不落库。
 */
public interface IScriptEditor {

    /** 流程定义保存时调用。 */
    void onSave(Collection<String> refs);

    /** 版本复制时返回新的脚本引用。 */
    String onVersionCopy(String ref);

    /** 流程定义删除时调用。 */
    void onDelete(Collection<String> refs);

    /** 兼容历史设计数据时把内联正文转换为引用；实现可原样返回。 */
    String normalize(String ref, String scriptType);

    /**
     * 导入流程时按正文重建脚本。
     *
     * @param contents 旧引用 -> 脚本正文
     * @param refTypes 旧引用 -> 脚本类型标签
     * @return 旧引用 -> 新引用
     */
    Map<String, String> onImport(Map<String, String> contents, Map<String, String> refTypes);
}
