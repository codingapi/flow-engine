package com.codingapi.flow.script.ref;

/**
 * 脚本正文的持久化端口。
 * <p>
 * 迁移期由旧脚本仓储（{@code LegacyScriptKeyGateway}）实现；切换到新一代脚本框架后，
 * 换成一个委托 {@code ScriptKeyRefContext} 的实现即可，业务侧（批量持久化、导入导出）不需要改动。
 * <p>
 * 只处理「正文 → key」这一个方向：读方向由 {@link #contentOf(String)} 提供，
 * 值对象 {@code ScriptKeyRef} 本身不负责落库。
 */
public interface FlowScriptKeyGateway {

    /**
     * 保存一份新的脚本正文并返回新分配的 key。
     *
     * @param metaType 脚本槽位类型，取值见 {@link FlowScriptTypes}
     * @param content  脚本正文
     * @return 新分配的脚本 key
     */
    String persist(String metaType, String content);

    /**
     * 按 key 读取脚本正文。
     *
     * @param key 脚本 key
     * @return 脚本正文，不存在时返回 null
     */
    String contentOf(String key);

    /**
     * 删除脚本。
     *
     * @param key 脚本 key
     */
    void delete(String key);
}
