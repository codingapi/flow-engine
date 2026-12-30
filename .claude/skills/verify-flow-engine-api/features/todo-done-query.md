# 待办、已办与身份范围

> 模块为示例应用 REST 接口，范围为待办、已办与身份范围。前置见[验证说明](../SKILL.md)。

张三按身份查询待办，办理后核对记录迁移。

## Sub-features

- `query-todo` 查询用户待办，默认返回该用户全部身份的待办。
- `query-todo-locked` 传 `identityScope=LOCKED` 时只返回当前身份（含 `X-Operator-Identity`）的待办。
- `query-done` 查询用户已办，办理通过后出现对应记录且 `recordState=1`、`flowState=2`。
- `query-notify` 查询用户抄送记录，种子基线下为空列表且 `success=true`。
- `query-list` 查询全量流程记录列表。
- `query-transition` 办理一条待办后，待办总数减 1、已办总数加 1。

## How to get to it (user POV)

- 张三登录后，分别用 `GET /api/query/record/todo`、`GET /api/query/record/done`、`GET /api/query/record/notify`、`GET /api/query/record/list` 查待办、已办、抄送和全量记录。
- 通过 `GET /api/cmd/record/detail` 读取待办详情，`POST /api/cmd/record/action` 办理并回查。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-todo-done-query --feature todo-done-query --port 19452
```

1. 读取待办、已办、抄送和全量列表。张三的两条种子待办都在全量列表中，初始已办和抄送为空。
2. 只传 `X-Operator-Identity` 时待办保持全量。加 `identityScope=LOCKED` 后，默认身份和 `department1` 各返回一条，两集合的并集等于全部待办。再用 `lockIdentity=true` 与 `operatorIdentity=department1` 验证同一结果。
3. 通过默认身份对应的待办。待办集合只减少该 ID，已办集合只增加该 ID，记录满足 `recordState=1`、`flowState=2`。

按 `artifacts/verify-flow-engine-api/api-todo-done-query/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

空抄送列表只验证基线。含抄送记录的正向校验见[真实抄送](./notify.md)。仅登录后切换身份并不会自动限定查询范围。
