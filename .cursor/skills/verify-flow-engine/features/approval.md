# 审批操作、表单与生命周期

> 模块 flow-engine-framework · 范围为审批操作、表单与生命周期 · 前置见[运行说明](../SKILL.md)。

发起人填报，审批人办理，管理员干预。业务集成调用流程服务后需核对记录、待办与合并关系。

## Sub-features

- `actions` 保存、通过、拒绝、加减签、委派、退回、转办和自定义操作。
- `plan` 预检与实际提交。
- `merge` 多审批人、合并与部分办理。
- `lifecycle` 管理与补偿。

## How to get to it (user POV)

调用 `FlowService` 的 create、detail、processNodes、precheck、action，按业务状态调用 urge、revoke、delete、reissue、resetSubProcess 或 forceSync。示例页面入口为待办中心。

## Driving it with verify-libraries

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-approval --scope java
```

在仓库根目录执行。命令运行该层所有用例，在 `artifacts/verify-libraries/lib-approval/suites.json` 中按 `feature=approval` 读取源文件与逐条结果。重复执行请更换编号。

| 场景 | 代表性测试类或包 | 预期结果 |
|---|---|---|
| 保存、通过、拒绝、加减签、委派、退回、转办和自定义操作 | `FlowAddAuditServiceTest`、`FlowIssue266ReduceAuditTest`、`FlowIssue239TransferDelegateModeTest`、`FlowCustomActionFormDataServiceTest` | 新办理人正确，委派完成后交还，减签保留当前审批人。检查意见、签名和读写权限。 |
| 预检与实际提交 | `FlowIssue343ActionPrecheckTest`、`FlowIssue346PassPrecheckTest`、`FlowFieldPermissionScenarioTest` | 预检能给出选人和分支要求，提交重新校验意见与签名，已办记录及无权操作被拒绝。 |
| 多审批人、合并与部分办理 | `FlowMergeableServiceTest`、`FlowIssue240MergePartialApproveTest`、`FlowIssue265MergeAuditModeTest` | 合并列表选中的记录被处理，未选中的待办保留，拒绝或撤回后再次核对。 |
| 管理与补偿 | `FlowDeleteServiceTest`、`FlowUrgeServiceTest`、`FlowRevokeServiceTest`、`FlowReissueServiceTest`、`FlowForceSyncServiceTest` | 删除清理相关记录，催办有间隔限制，重新发起创建独立实例，同步只处理目标。 |

## Gotchas

接口预检与真实提交分开核验。加签顺序决定新审批人何时能看到待办，详见 [PC 端办理](../../../../.claude/skills/verify-flow-engine/features/approval-actions.md)。
