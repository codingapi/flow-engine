# 流程保存、导出与两种导入

> 模块为示例应用 REST 接口，范围为流程保存、导出与两种导入。前置见[验证说明](../SKILL.md)。

流程管理员维护设计并处理编码冲突与覆盖导入。

## Sub-features

- `workflow-list` 列出全部流程，能看到种子流程 `identity-demo`。
- `workflow-load` 按流程 id 加载完整设计 JSON，包含 `START/APPROVAL/END` 节点。
- `workflow-save` 修改流程标题后保存，并通过再次加载确认生效。
- `workflow-export` 导出带 `format/schemaVersion/workflow/versions/groovyScripts` 的迁移 JSON，并带下载文件名。
- `workflow-import` 以 Base64 内容导入导出 JSON，生成新的流程 id，源编码不存在时保留原编码，已存在时生成随机流程编码。
- `workflow-exists` 按流程编码查询存在性，存在为 `true`，不存在为 `false`。
- `workflow-replace` 按原编码覆盖导入，复查标题和编码。

## How to get to it (user POV)

- 通过 `GET /api/query/workflow/list` 取得流程 ID，使用 `GET /api/cmd/workflow/load` 读取设计，使用 `POST /api/cmd/workflow/save` 保存。
- 通过 `GET /api/cmd/workflow/export` 导出文件，使用 `POST /api/cmd/workflow/import` 验证增量和覆盖导入，通过 `GET /api/cmd/workflow/exists` 按编码检查结果。
- 使用 `POST /api/cmd/workflow/remove` 删除本次创建的副本。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-workflows --feature workflows --port 19452
```

1. 列表找到 `identity-demo` 后加载，确认开始、审批、结束节点顺序。查询有效与缺失编码，分别返回真与假。修改标题、重新加载，再恢复原标题并回读。
2. 导出应下载 `workflow_流程ID.json`，格式为 `flow-engine-workflow`，`schemaVersion=1`，版本与脚本集合均非空。以 Base64 内容增量导入，复查新 ID 与编码均不同，标题不变。
3. 导出副本、修改副本标题，再用 `REPLACE` 导入副本文件，检查标题恢复且编码一致。移除副本后再次增量导入，核对编码保持且 ID 为新值。

按 `artifacts/verify-flow-engine-api/api-workflows/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

导出返回 JSON 文件内容，导入的 `file` 字段应为 Base64 文本。覆盖试验只针对本次创建的副本。
