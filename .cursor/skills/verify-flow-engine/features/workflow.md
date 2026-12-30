# 流程定义、路由与子流程

> 模块 flow-engine-framework · 范围为流程定义、路由与子流程 · 前置见[运行说明](../SKILL.md)。

建模人员保存流程，发起人提交表单，审批人按条件或人工选择进入下游，主流程等待子流程完成。

## Sub-features

- `definition` 新建、校验、版本快照、迁移。
- `routing` 分支、执行顺序、自动节点、延迟任务重启恢复与回退。
- `sub-process` 创建、结果、失败保护与重置。

## How to get to it (user POV)

在设计器配置节点、表单和版本，保存启用后从待办中心发起。Java 集成可从 `WorkflowBuilder` 创建定义，交给 `WorkflowService`，再从 `FlowService` 发起及查询。

## Driving it with verify-libraries

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-workflow --scope java
```

在仓库根目录执行。命令运行该层所有用例，在 `artifacts/verify-libraries/lib-workflow/suites.json` 中按 `feature=workflow` 读取源文件与逐条结果。重复执行请更换编号。

| 场景 | 代表性测试类或包 | 预期结果 |
|---|---|---|
| 新建、校验、版本快照、迁移 | `WorkflowBuilderTest`、`WorkflowNodeIdValidationTest`、`WorkflowTransferServiceTest` | 重复节点标识被拒，导入后定义、脚本和当前版本一致。 |
| 分支、执行顺序、自动节点与回退 | `FlowAllNodeTypesNestedServiceTest`、`FlowParallelJoinServiceTest`、`RouterNodePlacementTest` | 核对节点工厂和嵌套树，条件与包容的默认路径独立执行。并行未汇聚时不得提前生成下游待办，退回历史保留。 |
| 创建、结果、失败保护与重置 | `FlowSubProcessEnhancementServiceTest`、`FlowSubProcessLoopGuardTest`、`FlowSubProcessResetServiceTest` | 子流程按组完成后推进主流程。检查重置后新旧聚合组、重复触发及递归防护。 |

按[延迟任务恢复机制](../../../../docs/capabilities/flow-engine-framework/delay.md)补做跨进程核验。预先构建示例 JAR，待办进入延迟后停止本次实例。检查离线 H2 中存在一条待触发任务，等到期后重启同一数据库，复核同一实例只收到一条下游待办。办理后应正常结束，延迟任务表不再有该流程的任务。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-restart --run-id delay-restart --port 19453
```

查看 `artifacts/verify-flow-engine-api/delay-restart/summary.json`，核对两个进程号不同，`beforeStoppedAt < triggerTime < restartAt`，`beforeTasks=1`、`afterTasks=0`，清理后仍可读取证据。

## Gotchas

在 [复杂流程](../../../../.claude/skills/verify-flow-engine/features/complex-routing-flows.md) 复核浏览器实际路径。[子流程重置](../../../../.claude/skills/verify-flow-engine-api/features/sub-process-reset.md) 由公开接口验证，详情中的能力标记不能证明用户点过重置按钮。
