# 子流程重置与再次汇聚

> 模块为示例应用 REST 接口，范围为子流程重置与再次汇聚。前置见[验证说明](../SKILL.md)。

主流程下游审批人将已结束的子流程退回重走。

## Sub-features

- `sub-wait` 主流程挂起，子流程开始记录由李四办理。
- `sub-reset` 子流程完成后，张三从下游待办发起重置。
- `sub-resume` 新子流程结束，主流程恢复并完成。

## How to get to it (user POV)

- 使用工作流设计接口保存父子定义，经 `POST /api/cmd/record/create` 和 `POST /api/cmd/record/action` 发起与办理。
- 从 `GET /api/query/record/todo` 获取子流程实例 ID，查看 `GET /api/cmd/record/detail` 的 `resetSubProcess`，使用 `POST /api/cmd/record/subProcess/reset` 重置。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-sub-process-reset --feature sub-process-reset --port 19452
```

1. 创建独立子流程及包含子流程、审批节点的主流程。设置 `resettable=true` 和 `submit=false`。主流程通过开始节点后，李四得到子流程待办，张三尚无下游待办。
2. 李四通过后张三详情允许重置。空 `resetInstanceProcessIds` 应返回 `validation.field.required`。提交下游 `recordId` 和真实子流程实例 ID。
3. 复查张三待办消失，李四的新子流程 ID 与原 ID 不同。李四再次通过后张三得到同一主流程的新记录。通过后在张三已办确认 `flowState=2`。

按 `artifacts/verify-flow-engine-api/api-sub-process-reset/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

种子流程无子流程节点。此页经公开接口独立创建父与子，默认自引用脚本不可直接使用。重置必须填写子流程的 `processId`，不要填子流程开始节点的 `recordId`。
