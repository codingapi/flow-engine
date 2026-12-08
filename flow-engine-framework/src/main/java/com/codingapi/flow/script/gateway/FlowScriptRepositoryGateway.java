package com.codingapi.flow.script.gateway;

import com.codingapi.flow.script.ref.FlowScriptRef;

import java.util.Collection;
import java.util.List;

/**
 * 脚本存储端口：框架只描述「存什么」，具体存储由 infra-script 提供。
 */
public interface FlowScriptRepositoryGateway {

    /**
     * 按 key 读取脚本；不存在返回 null。
     *
     * @param key 脚本 key
     * @return 脚本引用（key + content）
     */
    FlowScriptRef load(String key);

    /**
     * 保存脚本（新脚本生成 key 并回填到入参 ref）。
     *
     * @param metaType 脚本类型
     * @param ref      脚本引用
     * @return 保存后的引用
     */
    FlowScriptRef save(String metaType, FlowScriptRef ref);

    /**
     * 批量保存（新脚本生成 key 并回填）。
     *
     * @param records 脚本记录
     */
    void saveAll(List<FlowScriptRecord> records);

    /**
     * 保存草稿（用于 KEY 视图兼容：新节点默认脚本需要先有 key 供旧前端读取）。
     *
     * @param metaType 脚本类型
     * @param ref      脚本引用
     * @return 保存后的引用
     */
    FlowScriptRef saveDraft(String metaType, FlowScriptRef ref);

    /**
     * 按 key 批量删除。
     *
     * @param keys 脚本 key
     * @return 删除数量
     */
    int deleteByKeys(Collection<String> keys);

    /**
     * 查询脚本声明的元数据类型；不存在返回 null。
     *
     * @param key 脚本 key
     * @return metaType
     */
    String metaTypeOf(String key);
}
