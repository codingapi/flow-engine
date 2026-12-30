# 催办、撤回、删除与二次发起

> 模块为示例应用 REST 接口，范围为催办、撤回、删除与二次发起。前置见[验证说明](../SKILL.md)。

发起人管理已提交的申请，管理员复制已完成的流程。

## Sub-features

- `record-urge` 催办一次后立即重复，验证催办间隔生效。
- `record-revoke` 撤回开始记录，检查下游待办消失。
- `record-delete` 删除已回到开始节点的待办。
- `record-reissue` 管理员重新发起已完成的申请，保留原记录。

## How to get to it (user POV)

- 发起与通过见[发起、预览与审批](./start-and-approval.md)。读取 `GET /api/cmd/record/detail` 返回的 `urge`、`revoke` 与 `reissue`。
- 对原记录分别调用 `POST /api/cmd/record/urge`、`POST /api/cmd/record/revoke`、`POST /api/cmd/record/delete`，二次发起调用 `POST /api/cmd/record/reissue`。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-record-lifecycle --feature record-lifecycle --port 19452
```

1. 提交开始节点，确认张三得到待办，管理员已办详情允许催办和撤回。首次催办成功，立即重复得到 `record.urge.limit`，张三待办仍在。
2. 撤回后张三待办恢复基线，管理员待办出现原开始记录。删除后管理员待办和全量列表都找不到该记录。
3. 另办完一条流程。张三重新发起应得到 `permission.access.denied`。管理员按 `sourceRecordId` 重发，复查新流程 ID 不同、主题沿用原值、起始待办归管理员，原已办仍为 `flowState=2`。

按 `artifacts/verify-flow-engine-api/api-record-lifecycle/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

只有尚未流转或撤回至开始节点的待办可删除。重复催办校验的是服务端间隔，不代表外部通知系统已经送达。
