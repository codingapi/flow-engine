# 运行中流程同步

> 模块为示例应用 REST 接口，范围为运行中流程同步。前置见[验证说明](../SKILL.md)。

流程管理员将选中的实例切换到最新流程设计快照。

## Sub-features

- `sync-select` 按编码列出运行中实例，保留未选中实例作为对照。
- `sync-access` 普通用户不能同步。
- `sync-apply` 管理员同步后复查运行时快照，重复同步会跳过。

## How to get to it (user POV)

- 通过 `GET /api/query/record/running` 按 `workCode` 选择实例，`POST /api/cmd/workflow/save` 保存修改后的定义。
- 使用 `POST /api/cmd/record/forceSync` 提交 `workCode`、`processIds`，再从运行中列表复查。权限查询见[登录与用户管理](./accounts.md)。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-force-sync --feature force-sync --port 19452
```

1. 获取 `identity-demo` 的运行中列表，逐实例记录 `workflowRuntimeId`，选中其中一个实例。只更新设计标题。
2. 张三提交同步应得到 `permission.access.denied`，快照集合完全不变。管理员提交同一请求，`syncedProcessIds` 必须仅含选中流程。
3. 重新查询。选中项的运行时 ID 已更新，其他项保持原值。重复同步时选中项出现在 `skippedProcessIds` 中。恢复原始标题并回读。

按 `artifacts/verify-flow-engine-api/api-force-sync/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

需要至少两个运行中实例。同步使用流程实例 `processId`，不能传开始节点的 `recordId`。
