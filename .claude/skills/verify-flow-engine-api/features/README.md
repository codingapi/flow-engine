# Flow Engine 接口功能地图

> 模块为示例应用 REST 接口，范围包括登录、用户、流程设计、记录、查询和脚本。前置见[技能说明](../SKILL.md)。

## 执行方式

从仓库根目录运行以下命令。需要已构建的示例应用，具体依赖见[启动步骤](../SKILL.md#launch)。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-all --feature all --port 19451
```

每页包含可从新终端单独运行的命令，使用独立 H2 实例。全量命令按表中顺序在同一新实例执行。每次执行使用未占用的端口和新的运行编号，已有证据会保留。页面中的业务入口用于核对每个请求，均由命令实际发出。

## 功能索引

| 功能 | 核验范围 |
|---|---|
| [登录与用户管理](./accounts.md) | 示例系统维护账号，登录者查询同步权限。 |
| [动作预检](./action-precheck.md) | 审批人查看提交时的选人要求，确认校验不会推进流程。 |
| [Mock 沙箱隔离](./mock-sandbox.md) | 管理员用独立实例模拟送审、审批及清理，复核真实待办。 |
| [待办、已办与身份范围](./todo-done-query.md) | 张三按身份查询待办，办理后核对记录迁移。 |
| [发起、预览与审批](./start-and-approval.md) | 管理员指定张三审批，核对开始、办理、归档三个状态。 |
| [催办、撤回、删除与二次发起](./record-lifecycle.md) | 发起人管理已提交的申请，管理员复制已完成的流程。 |
| [运行中流程同步](./force-sync.md) | 流程管理员将选中的实例切换到最新流程设计快照。 |
| [设计模板、启停与版本](./workflow-design.md) | 流程管理员创建含自定义动作的定义，管理版本并移除验证定义。 |
| [流程保存、导出与两种导入](./workflows.md) | 流程管理员维护设计并处理编码冲突与覆盖导入。 |
| [真实抄送](./notify.md) | 流程创建者在抄送列表看到来自新流程的通知。 |
| [子流程重置与再次汇聚](./sub-process-reset.md) | 主流程下游审批人将已结束的子流程退回重走。 |
| [脚本编译、草稿、发布与节点视图](./scripts.md) | 脚本编辑者校验语法、试运行、维护脚本内容，并验证兼容入口。 |

## 可复查的结果

- 全量运行从仓库 Java 控制器、[脚本接口契约](../../../../docs/Integration/rest-api.md)及示例登录路径取得预期的 HTTP 方法和路径。每个入口必须至少成功一次，预期拒绝单独核对错误码。
- `artifacts/verify-flow-engine-api/api-all/summary.json` 的 `passed` 与 `selected` 应一致，`missing` 为空，`ok`、`cleanup` 和 `evidenceAfterCleanup` 为真。单页执行时 `missing` 是全项目其余未覆盖入口。
- `steps` 记录顺序、功能 ID、入口和文件名。查看同目录中的编号 JSON，按 `recordId`、`processId`、工作流编码或脚本键串起写请求与回读。初始化请求归入 `baseline`。
- 缺少种子、接口不可用或返回不符合预期时检查失败所在的原始命令、退出状态和已保留证据。没有 `ok=true` 就不能将该次运行视作通过。
