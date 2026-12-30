# Flow Engine 全项目功能地图

> 模块为示例应用和开发库 · 范围为本地可执行入口 · 前置见[构建与运行](../SKILL.md)。

## 按使用方式选择

| 使用者 | 功能地图 | 可复核结果 |
|---|---|---|
| 电脑端用户和流程管理员 | [PC 功能页](../../../../.claude/skills/verify-flow-engine/features/README.md) | 登录、用户、身份、待办、审批、模拟、设计、版本和复杂路由 |
| 手机网页用户 | [移动功能页](../../../../.claude/skills/verify-flow-mobile/features/README.md) | 触屏操作、权限、详情、表单、合并、抄送、父子流程与管理动作 |
| 服务集成方 | [HTTP 功能页](../../../../.claude/skills/verify-flow-engine-api/features/README.md) | 控制器及依赖接口的成功响应、拒绝条件与后续回读 |

## 按开发能力选择

| 功能 | 对应代码 | 核验分组 |
|---|---|---|
| [流程定义、路由与子流程](./workflow.md) | flow-engine-framework | `workflow` |
| [审批操作、表单与生命周期](./approval.md) | flow-engine-framework | `approval` |
| [操作人、选人和多身份](./operator.md) | flow-engine-framework | `operator` |
| [脚本引用、执行和兼容性](./scripting.md) | flow-engine-framework / infra-script | `scripting` |
| [Spring 接入、事件与数据边界](./integration.md) | starter / infra-db / example | `integration` |
| [前端组件与审批交互](./components.md) | flow-frontend | `components` |

## 全量核验

查看[逐页验收结果](../evidence/README.md)和[机器可读报告](../evidence/report.json)。

```bash
.cursor/skills/verify-flow-engine/scripts/verify-map --run-id full-map
```

从仓库根目录执行。按运行编号查看 `artifacts/verify-map/full-map/report.json`。每组保留自己的退出码和证据。检查时区分已运行、已通过和缺少证据。不得用 HTTP 成功抵消浏览器失败，也不得用配置保存代替后续状态。

接口地图以 Java 控制器和脚本契约为准。页面路由来源为前端子模块的 `apps/app-pc/src/config/routers.tsx` 与 `apps/app-mobile/src/config/routers.tsx`。PC 覆盖 `/`、`/login`、`/user`、`/design`、`/todo`、`/mock`，移动覆盖 `/`、`/login`、`/todo`、`/approval`。均使用 hash 路由。
