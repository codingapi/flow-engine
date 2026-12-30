# 动作预检

> 模块为示例应用 REST 接口，范围为动作预检。前置见[验证说明](../SKILL.md)。

审批人查看提交时的选人要求，确认校验不会推进流程。

## Sub-features

- `precheck-approval` 对审批待办执行通过动作预检，返回该记录的确认需求。
- `precheck-start` 对开始节点记录执行通过动作预检，返回该记录的确认需求。
- `precheck-readonly` 预检前后待办列表与记录状态完全不变。
- `precheck-validation` 空 `records` 等非法输入返回校验错误，不抛 500。

## How to get to it (user POV)

- 张三登录后进入待办，使用 `GET /api/query/record/todo` 和 `GET /api/cmd/record/detail` 读取记录及其可执行动作。
- 管理员通过 `POST /api/cmd/record/create` 新建开始记录。两人分别向 `POST /api/cmd/record/precheck` 提交记录、表单与动作，核对结果后管理员使用 `POST /api/cmd/record/delete` 删除未提交记录。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-action-precheck --feature action-precheck --port 19452
```

1. 先读张三的待办，另建一条未提交的开始记录。利用各自的表单和通过动作 ID 分别预检。
2. 每次结果只含目标记录，`manualNodeSelectRequired`、`confirmationUndetermined` 均为假，`options` 为空。复查张三待办集合不变，两条详情的 `recordState`、`flowState` 均为 0。
3. 空 `records` 必须得到 `validation.field.required`，提示包含 `records`。删除未提交记录并复查全量列表。

按 `artifacts/verify-flow-engine-api/api-action-precheck/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

预检使用 `records` 数组。通过动作的 ID 要从当前记录的 `actions` 读取。看不到待办变化只说明外部状态未推进，不能据此判定内部分发了哪些事件。
