# Mock 沙箱隔离

> 模块为示例应用 REST 接口，范围为 Mock 沙箱隔离。前置见[验证说明](../SKILL.md)。

管理员用独立实例模拟送审、审批及清理，复核真实待办。

## Sub-features

- `mock-create` 流程管理员创建 Mock 沙箱并得到 `mockKey`。
- `mock-isolated-write` 沙箱内创建流程并提交开始节点，沙箱待办出现新审批待办。
- `mock-real-unchanged` 沙箱操作前后，真实待办列表总数与记录 id 完全不变。
- `mock-clean` 调用清理接口删除沙箱。
- `mock-expired-key` 清理后带旧 `mockKey` 查询返回明确的 `mock.instance.notFound` 错误。
- `mock-denied` 普通账号创建沙箱被拒绝。
- `mock-complete` 审批结束后复查沙箱已办。

## How to get to it (user POV)

- 通过 `POST /api/cmd/workflow/mock` 获取沙箱标识。使用 `POST /api/cmd/record/create`、`POST /api/cmd/record/action` 模拟发起与审批。
- 用 `GET /api/query/record/todo` 和 `GET /api/query/record/done` 对照查询。沙箱内操作和查询都带 `mockKey`，真实库查询省略该参数。
- 将沙箱标识作为 `id` 传给 `POST /api/cmd/workflow/cleanMock` 清理。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-mock-sandbox --feature mock-sandbox --port 19452
```

1. 张三创建沙箱必须得到 `permission.access.denied`。记录真实待办集合，管理员创建沙箱并确认内部待办为空。
2. 在同一 `mockKey` 下发起、提交并完成审批。审批详情的主题为「模拟」，已办状态 `flowState=2`，真实待办 ID 集合保持不变。
3. 清理后用同一标识查询待办，必须返回 `mock.instance.notFound`，再查真实待办仍与基线一致。

按 `artifacts/verify-flow-engine-api/api-mock-sandbox/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

只有记录命令及查询使用 `mockKey`。沙箱与真实库可能出现相同记录编号，须核对表单、用户、所属沙箱。
