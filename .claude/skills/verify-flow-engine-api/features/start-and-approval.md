# 发起、预览与审批

> 模块为示例应用 REST 接口，范围为发起、预览与审批。前置见[验证说明](../SKILL.md)。

管理员指定张三审批，核对开始、办理、归档三个状态。

## Sub-features

- `start-create` 按流程编码与表单数据创建流程记录，返回开始节点记录 id。
- `start-detail` 查看开始节点待办详情，包含 `nodeType=START` 与可执行动作列表。
- `start-submit` 提交开始节点通过动作，为发起人指定的审批人生成审批待办。
- `approval-detail` 审批人查看审批待办详情，表单数据与动作列表正确。
- `approval-pass` 审批人执行通过动作，流程结束且记录状态变为已办/已完成。
- `start-preview` 办理前查看流程节点预览与当前审批状态。

## How to get to it (user POV)

- 通过 `GET /api/cmd/workflow/load` 获取节点与动作 ID，管理员用 `POST /api/cmd/record/create` 发起。
- 通过 `GET /api/cmd/record/detail` 查看开始节点与审批节点，分别以管理员及张三登录，使用 `POST /api/cmd/record/action` 提交。
- 节点预览使用 `POST /api/cmd/record/processNodes`。待办、已办查询分别使用 `GET /api/query/record/todo` 和 `GET /api/query/record/done`。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-start-and-approval --feature start-and-approval --port 19452
```

1. 读取管理员和张三的种子账号，取 `identity-demo` 的真实节点与动作 ID。指定张三后创建主题为「发起审批」的记录，检查开始节点有 `PASS` 和 `SAVE`，张三待办尚未增加。
2. 提交开始节点后用待办集合差集定位记录。检查流程 ID 及表单主题一致，动作包含通过、拒绝、保存、加签、转办、退回、委派。
3. 按记录 ID 查看节点预览，顺序为 `START → APPROVAL → END`，审批节点为 `PROCESSING`。提交通过后重新查询已办与待办，确认目标记录从待办消失并以 `recordState=1`、`flowState=2` 进入已办。

按 `artifacts/verify-flow-engine-api/api-start-and-approval/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

创建流程只产生开始节点记录。审批人的待办要等开始节点提交后才出现。单人审批不展示减签，别用全部动作配置代替可执行动作列表。
