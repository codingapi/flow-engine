# 真实抄送

> 模块为示例应用 REST 接口，范围为真实抄送。前置见[验证说明](../SKILL.md)。

流程创建者在抄送列表看到来自新流程的通知。

## Sub-features

- `notify-create` 创建包含抄送节点的定义并实际发起。
- `notify-visible` 核对抄送与待办列表的差异。

## How to get to it (user POV)

- 通过 `POST /api/cmd/workflow/create-node` 添加 `NOTIFY` 节点并保存流程。提交开始记录后分别查询 `GET /api/query/record/notify` 和 `GET /api/query/record/todo`。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-notify --feature notify --port 19452
```

1. 从 `identity-demo` 复用表单，保存 `START → NOTIFY → END`。记录管理员抄送列表的 ID 集合。
2. 管理员创建并通过开始记录。复查抄送，集合仅增加一项，新项 `nodeType=NOTIFY`、`notify=true`。记录属于刚发起的流程，管理员待办中无该条记录。

按 `artifacts/verify-flow-engine-api/api-notify/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

默认抄送脚本返回创建者。种子库没有真实抄送，空列表不足以证明送达。
