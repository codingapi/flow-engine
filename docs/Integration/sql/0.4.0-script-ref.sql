-- =============================================================================
-- flow-engine 脚本 REF 模型：数据库结构
-- =============================================================================
-- 用途：
--   流程定义中的脚本字段是 FlowScriptRef（key + content），落库 JSON 只写 key；
--   脚本正文统一存放到 t_script_key（由 springboot-script-starter 提供仓储与实体）。
--   t_groovy_script / t_groovy_script_temp 仅保留历史数据。
--
-- 结构说明：
--   1. t_flow_workflow / t_flow_workflow_version 的 nodes/strategies/operatorCreateScript
--      结构不变（仍是 key），无需迁移流程定义。
--   2. 迁移脚本一律写入 READY：草稿清理器按状态 + 时间删除，不看业务引用。
--   3. 表名、列名与 springboot-script-infra 的 ScriptKeyRefEntity 一致；ddl-auto=update
--      的环境会自动建表，本脚本用于手工管理表结构的生产环境。
-- =============================================================================


-- -----------------------------------------------------------------------------
-- 1. 新建脚本表
-- -----------------------------------------------------------------------------
-- MySQL：
CREATE TABLE IF NOT EXISTS t_script_key (
    id          VARCHAR(64)  NOT NULL,
    meta_type   VARCHAR(64)  NULL,
    content     LONGTEXT     NOT NULL,
    update_time BIGINT       NULL,
    status      VARCHAR(16)  NULL,
    PRIMARY KEY (id)
);

-- H2 / 达梦（DM）使用 CLOB：
-- CREATE TABLE t_script_key (
--     id          VARCHAR(64)  NOT NULL,
--     meta_type   VARCHAR(64)  NULL,
--     content     CLOB         NOT NULL,
--     update_time BIGINT       NULL,
--     status      VARCHAR(16)  NULL,
--     PRIMARY KEY (id)
-- );


-- -----------------------------------------------------------------------------
-- 2. 迁移正式脚本（t_groovy_script）
-- -----------------------------------------------------------------------------
-- meta_type 与 FlowScriptTypes 的命名一致：flow.<type_two>。
INSERT INTO t_script_key (id, meta_type, content, update_time, status)
SELECT id,
       CONCAT('flow.', type_two),
       script,
       update_time,
       'READY'
  FROM t_groovy_script
 WHERE id IS NOT NULL;

-- 达梦写法（DM 支持 || 拼接）：
-- INSERT INTO t_script_key (id, meta_type, content, update_time, status)
-- SELECT id, 'flow.' || type_two, script, update_time, 'READY'
--   FROM t_groovy_script WHERE id IS NOT NULL;


-- -----------------------------------------------------------------------------
-- 3. 迁移临时脚本（t_groovy_script_temp）
-- -----------------------------------------------------------------------------
-- 注意：必须迁成 READY，见文件头结构说明第 2 条。
INSERT INTO t_script_key (id, meta_type, content, update_time, status)
SELECT id,
       CONCAT('flow.', type_two),
       script,
       update_time,
       'READY'
  FROM t_groovy_script_temp
 WHERE id IS NOT NULL
   AND id NOT IN (SELECT id FROM t_script_key);


-- -----------------------------------------------------------------------------
-- 4. 结构自检
-- -----------------------------------------------------------------------------
-- 4.1 行数核对：t_script_key 应覆盖两张旧表的并集（按 id 去重）
-- SELECT (SELECT COUNT(DISTINCT id) FROM t_groovy_script)
--      + (SELECT COUNT(DISTINCT id) FROM t_groovy_script_temp)
--      - (SELECT COUNT(DISTINCT t.id) FROM t_groovy_script t
--         JOIN t_groovy_script_temp tt ON tt.id = t.id)                       AS expected,
--        (SELECT COUNT(*) FROM t_script_key)                                   AS actual;

-- 4.2 正文核对（抽样）：迁移前后正文必须完全一致
-- SELECT g.id, g.script, s.content
--   FROM t_groovy_script g
--   LEFT JOIN t_script_key s ON s.id = g.id
--  WHERE s.id IS NULL OR s.content <> g.script
--  LIMIT 20;

-- 4.3 元数据类型不能为空（FlowScriptTypes 已注册的类型）
-- SELECT id, meta_type FROM t_script_key WHERE meta_type IS NULL OR meta_type = '';

-- 4.4 状态核对：迁移后不应存在 DRAFT
-- SELECT status, COUNT(*) FROM t_script_key GROUP BY status;


-- -----------------------------------------------------------------------------
-- 5. 回滚
-- -----------------------------------------------------------------------------
-- 如需回退到旧表结构，保留 t_groovy_script / t_groovy_script_temp 即可；
-- t_script_key 确认无引用后再手工 DROP。
