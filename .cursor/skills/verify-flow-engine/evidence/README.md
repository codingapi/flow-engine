# Flow Engine 本地验收记录

> 模块为示例应用和开发库 · 范围为[全项目功能地图](../features/README.md) · 复跑前按[技能说明](../SKILL.md)构建。

2026 年 12 月 30 日在本机完成 39 页核验，37 页自动检查全部通过，2 页存在失败。移动端 4 个场景失败，完整执行标记为 `complete=true`，通过标记为 `passed=false`，全量命令退出码为 1。[原始汇总](./report.json)保留每组退出码和运行基线。

| 范围 | 核验情况 |
|---|---|
| PC 13 页 | 19 个独立场景及 6 页设计器操作。分别核对 164 和 113 组浏览器截图与可访问性快照。 |
| 移动 8 页 | 触屏模式执行 22 个场景，通过 18 个，失败 4 个，保留 116 组截图与快照。 |
| HTTP 12 页 | 55 个入口各有成功响应。接口组共 237 次请求，含 12 次有意触发的拒绝，逐次校验业务错误码。 |
| 开发库 6 页 | Java 144 个测试文件共 690 项，前端 62 个测试文件共 344 项，全部通过，无跳过。 |

另用 `dev-acceptance-restart` 通过[延迟恢复核验](../features/workflow.md)。停机前一条任务持久化在 H2，停机期间到期，重启后同一实例收到一条审批待办，审批完成后任务表归零。这一组独立发出 25 次请求，未重复计入接口组。仅验证了正常停机与单实例重启。

## 复现失败

| 功能与证据子目录 | 操作 | 观察结果与检查位置 |
|---|---|---|
| 退回 `routing/back` | 张三打开待办，选择更多操作、退回、开始节点，填写意见并确定。 | `POST /api/cmd/record/action` 返回 HTTP 400。浏览器发送的 `advice.backNodeId` 是数组，服务端日志记录数组无法转成字符串。[字段声明](../../../../flow-engine-framework/src/main/java/com/codingapi/flow/pojo/body/FlowAdviceBody.java#L61) |
| 催办 `management/urge` | 发起人进入运行中实例的已办详情，先取消催办，再次操作并确认。 | 确认后 5 秒内未观察到 `/api/cmd/record/urge` 请求。[确认组件](https://github.com/codingapi/flow-frontend/blob/b65b7d4bde582de565a0100f02db740df8463882/packages/flow-mobile/flow-mobile-ui/src/components/popconfirm/index.tsx)定义了 `onConfirm`，操作面板仅绑定关闭事件。 |
| 撤回 `management/revoke` | 发起人打开另一条已提交的开始记录，先取消撤回，再次操作并确认。 | 同一确认组件，确认后 5 秒内未观察到 `/api/cmd/record/revoke` 请求。 |
| 重新发起 `management/reissue` | 张三通过后，管理员分别从已办、全部流程打开已完成实例。 | 两次详情均返回 `reissue=true`，两处都没有操作入口。[底栏判断](https://github.com/codingapi/flow-frontend/blob/b65b7d4bde582de565a0100f02db740df8463882/packages/flow-mobile/flow-mobile-approval/src/components/flow-approval/layout/presenter.ts#L32)对只读详情只检查撤回和催办。 |

从仓库根目录独立复核这两个分组。对照 `artifacts/verify-flow-mobile/<运行编号>/<证据子目录>/` 下的 `steps.jsonl`、`error.txt` 和操作前后截图。服务端接口通过不能抵消客户端失败。

```bash
.claude/skills/verify-flow-mobile/scripts/mobile.mjs --run-id repeat-routing --feature routing --port 19443
.claude/skills/verify-flow-mobile/scripts/mobile.mjs --run-id repeat-management --feature management --port 19447
```

## 其他观察与范围

- 移动合并列表中的日期采用 `YYYY-DD-MM`，与其他列表的年月日次序不一致。见[单条](https://github.com/codingapi/flow-frontend/blob/b65b7d4bde582de565a0100f02db740df8463882/packages/flow-mobile/flow-mobile-form/src/components/list/components/single-list.tsx#L93)及[多条](https://github.com/codingapi/flow-frontend/blob/b65b7d4bde582de565a0100f02db740df8463882/packages/flow-mobile/flow-mobile-form/src/components/list/components/multiple-list.tsx#L94)。
- [PC 设计器](https://github.com/codingapi/flow-frontend/blob/b65b7d4bde582de565a0100f02db740df8463882/packages/flow-design/src/components/design-editor/node-components/strategy/timeout.tsx#L57)将超时时间标为分钟，[框架](../../../../flow-engine-framework/src/main/java/com/codingapi/flow/manager/NodeStrategyManager.java#L34)直接将该值加到毫秒时间戳。种子配置为 `86400000`，本轮 `029-todo.json` 中首条待办的截止与创建时间相差 86,400,000 毫秒。未等待整天核实到期提醒。上述两项另列，未计入移动动作失败数。
- 基线为父仓库 `8f49cfb6` 和前端 `b65b7d4b`。运行环境为 macOS、Java 17、Node.js 24、本机 Chrome 159、独立 H2。移动网页使用 390 × 844 触屏视口。未做实体手机、生产数据库和外部消息送达测试。子流程重置在 PC 检查操作权限，由 HTTP 实际执行并复查下游。
- 功能页为统计单位。39 页共列出 220 个子功能条目，其中 PC 123 个、移动 22 个、接口 54 个、开发库 21 个。多个条目可由一次连续操作核验。自动命令核对业务结果，手工分步指令供定位，未逐行重复执行。组件测试、HTTP 请求与浏览器场景分别统计。已保留 393 组本地截图与快照，含失败现场。未将含本机路径、会话或表单内容的原始记录上传。

## 全量复跑

```bash
.cursor/skills/verify-flow-engine/scripts/verify-map --run-id dev-acceptance
```

完成后可用同一运行编号生成离线截图索引。全量命令在业务断言失败时退出码为 1，证据完整时仍可单独生成索引。

```bash
.cursor/skills/verify-flow-engine/scripts/view-evidence --run-id dev-acceptance
```

复跑时换用新编号。按[证据目录](../SKILL.md#evidence)查看本轮 `dev-acceptance` 对应的各组明细，文件名和实例编号会随每次运行变化。

## PC 浏览器

| 功能页 | 验证结果 | 证据 |
|---|---|---|
| [登录与首页导航](../../../../.claude/skills/verify-flow-engine/features/login-and-home.md) | 通过 | 1 个场景，8 组截图与快照 |
| [待办中心](../../../../.claude/skills/verify-flow-engine/features/todo-center.md) | 通过 | 1 个场景，9 组截图与快照 |
| [发起流程与审批动作](../../../../.claude/skills/verify-flow-engine/features/initiate-and-approve.md) | 通过 | 1 个场景，10 组截图与快照 |
| [操作身份切换](../../../../.claude/skills/verify-flow-engine/features/identity-switch.md) | 通过 | 1 个场景，6 组截图与快照 |
| [流程设计](../../../../.claude/skills/verify-flow-engine/features/workflow-design.md) | 通过 | 9 组设计器截图与快照 |
| [流程配置：基本信息与表单设计](../../../../.claude/skills/verify-flow-engine/features/workflow-design-form.md) | 通过 | 8 组设计器截图与快照 |
| [流程配置：画布、节点与策略](../../../../.claude/skills/verify-flow-engine/features/workflow-design-canvas.md) | 通过 | 12 组设计器截图与快照 |
| [流程配置：版本、导入导出与导出文件](../../../../.claude/skills/verify-flow-engine/features/workflow-versions-io.md) | 通过 | 12 组设计器截图与快照 |
| [流程模拟（Mock 测试）](../../../../.claude/skills/verify-flow-engine/features/workflow-mock.md) | 通过 | 1 个场景，14 组截图与快照 |
| [审批动作与流程管理操作](../../../../.claude/skills/verify-flow-engine/features/approval-actions.md) | 通过 | 13 个场景，110 组截图与快照 |
| [复杂流程：分支、路由与特殊节点](../../../../.claude/skills/verify-flow-engine/features/complex-routing-flows.md) | 通过 | 56 组设计器截图与快照 |
| [复杂流程：审批节点策略与字段权限](../../../../.claude/skills/verify-flow-engine/features/complex-approval-strategies.md) | 通过 | 16 组设计器截图与快照 |
| [用户管理](../../../../.claude/skills/verify-flow-engine/features/user-management.md) | 通过 | 1 个场景，7 组截图与快照 |

## 移动浏览器

| 功能页 | 验证结果 | 证据 |
|---|---|---|
| [登录与操作身份](../../../../.claude/skills/verify-flow-mobile/features/access.md) | 通过 | 2/2 个场景通过，14 组截图与快照 |
| [待办中心与抄送详情](../../../../.claude/skills/verify-flow-mobile/features/inbox.md) | 通过 | 2/2 个场景通过，9 组截图与快照 |
| [表单保存与审批](../../../../.claude/skills/verify-flow-mobile/features/approval.md) | 通过 | 3/3 个场景通过，15 组截图与快照 |
| [转办、委派、退回与加减签](../../../../.claude/skills/verify-flow-mobile/features/routing.md) | `back` 失败 | 4/5 个场景通过，23 组截图与快照 |
| [表单类型与自定义按钮](../../../../.claude/skills/verify-flow-mobile/features/configuration.md) | 通过 | 2/2 个场景通过，8 组截图与快照 |
| [签名、分支选人与合并审批](../../../../.claude/skills/verify-flow-mobile/features/decisions.md) | 通过 | 3/3 个场景通过，16 组截图与快照 |
| [或签与父子流程记录](../../../../.claude/skills/verify-flow-mobile/features/history.md) | 通过 | 2/2 个场景通过，15 组截图与快照 |
| [催办、撤回与重新发起](../../../../.claude/skills/verify-flow-mobile/features/management.md) | `urge`、`revoke`、`reissue` 失败 | 0/3 个场景通过，16 组截图与快照 |

## HTTP 接口

| 功能页 | 验证结果 | 证据 |
|---|---|---|
| [登录与用户管理](../../../../.claude/skills/verify-flow-engine-api/features/accounts.md) | 通过 | 15 次请求，其中 1 次按预期拒绝 |
| [动作预检](../../../../.claude/skills/verify-flow-engine-api/features/action-precheck.md) | 通过 | 13 次请求，其中 1 次按预期拒绝 |
| [Mock 沙箱隔离](../../../../.claude/skills/verify-flow-engine-api/features/mock-sandbox.md) | 通过 | 15 次请求，其中 2 次按预期拒绝 |
| [待办、已办与身份范围](../../../../.claude/skills/verify-flow-engine-api/features/todo-done-query.md) | 通过 | 12 次请求，其中 0 次按预期拒绝 |
| [发起、预览与审批](../../../../.claude/skills/verify-flow-engine-api/features/start-and-approval.md) | 通过 | 11 次请求，其中 0 次按预期拒绝 |
| [催办、撤回、删除与二次发起](../../../../.claude/skills/verify-flow-engine-api/features/record-lifecycle.md) | 通过 | 32 次请求，其中 2 次按预期拒绝 |
| [运行中流程同步](../../../../.claude/skills/verify-flow-engine-api/features/force-sync.md) | 通过 | 9 次请求，其中 1 次按预期拒绝 |
| [设计模板、启停与版本](../../../../.claude/skills/verify-flow-engine-api/features/workflow-design.md) | 通过 | 45 次请求，其中 2 次按预期拒绝 |
| [流程保存、导出与两种导入](../../../../.claude/skills/verify-flow-engine-api/features/workflows.md) | 通过 | 19 次请求，其中 0 次按预期拒绝 |
| [真实抄送](../../../../.claude/skills/verify-flow-engine-api/features/notify.md) | 通过 | 9 次请求，其中 0 次按预期拒绝 |
| [子流程重置与再次汇聚](../../../../.claude/skills/verify-flow-engine-api/features/sub-process-reset.md) | 通过 | 25 次请求，其中 1 次按预期拒绝 |
| [脚本编译、草稿、发布与节点视图](../../../../.claude/skills/verify-flow-engine-api/features/scripts.md) | 通过 | 24 次请求，其中 2 次按预期拒绝 |

另有 8 次基线请求用于登录和确认种子数据。下方按入口列出首次成功调用对应的证据文件，文件名中的序号可在本轮接口目录查找。

## 开发库

| 功能页 | 验证结果 | 证据 |
|---|---|---|
| [流程定义、路由与子流程](../features/workflow.md) | 通过 | 24 个测试文件，128 个用例 |
| [审批操作、表单与生命周期](../features/approval.md) | 通过 | 50 个测试文件，235 个用例 |
| [操作人、选人和多身份](../features/operator.md) | 通过 | 40 个测试文件，197 个用例 |
| [脚本引用、执行和兼容性](../features/scripting.md) | 通过 | 16 个测试文件，75 个用例 |
| [Spring 接入、事件与数据边界](../features/integration.md) | 通过 | 14 个测试文件，55 个用例 |
| [前端组件与审批交互](../features/components.md) | 通过 | 62 个测试文件，344 个用例 |

## 接口成功调用清单

| 方法和路径 | 本轮首次成功响应 |
|---|---|
| `GET /api/cmd/node-view/getScript` | `233-getScript.json` |
| `GET /api/cmd/record/detail` | `026-detail.json` |
| `GET /api/cmd/workflow/exists` | `159-exists.json` |
| `GET /api/cmd/workflow/export` | `167-export.json` |
| `GET /api/cmd/workflow/load` | `006-load.json` |
| `GET /api/cmd/workflow/meta` | `139-meta.json` |
| `GET /api/groovy-script/getMetadata` | `228-getMetadata.json` |
| `GET /api/groovy-script/getScript` | `227-getScript.json` |
| `GET /api/query/record/done` | `047-done.json` |
| `GET /api/query/record/list` | `036-list.json` |
| `GET /api/query/record/notify` | `054-notify.json` |
| `GET /api/query/record/running` | `107-running.json` |
| `GET /api/query/record/todo` | `007-todo.json` |
| `GET /api/query/workflow/list` | `005-list.json` |
| `GET /api/query/workflow/options` | `140-options.json` |
| `GET /api/query/workflow/permission/forceSync` | `010-forceSync.json` |
| `GET /api/query/workflow/versions` | `145-versions.json` |
| `GET /api/script/metadata` | `214-metadata.json` |
| `GET /api/script/metadata/{type}` | `215-flow.action-display.json` |
| `GET /api/script/metadata/{type}/schema` | `216-schema.json` |
| `GET /api/script/{key}` | `222-33Ik7YcEPul0qca0dz.json` |
| `GET /api/user/list` | `004-list.json` |
| `POST /api/cmd/node-view/save` | `234-save.json` |
| `POST /api/cmd/record/action` | `043-action.json` |
| `POST /api/cmd/record/create` | `025-create.json` |
| `POST /api/cmd/record/delete` | `035-delete.json` |
| `POST /api/cmd/record/forceSync` | `111-forceSync.json` |
| `POST /api/cmd/record/precheck` | `028-precheck.json` |
| `POST /api/cmd/record/processNodes` | `071-processNodes.json` |
| `POST /api/cmd/record/reissue` | `103-reissue.json` |
| `POST /api/cmd/record/revoke` | `084-revoke.json` |
| `POST /api/cmd/record/subProcess/reset` | `205-reset.json` |
| `POST /api/cmd/record/urge` | `081-urge.json` |
| `POST /api/cmd/workflow/changeState` | `141-changeState.json` |
| `POST /api/cmd/workflow/changeVersion` | `153-changeVersion.json` |
| `POST /api/cmd/workflow/cleanMock` | `049-cleanMock.json` |
| `POST /api/cmd/workflow/create` | `136-create.json` |
| `POST /api/cmd/workflow/create-custom-action` | `135-create-custom-action.json` |
| `POST /api/cmd/workflow/create-node` | `116-create-node.json` |
| `POST /api/cmd/workflow/deleteVersion` | `156-deleteVersion.json` |
| `POST /api/cmd/workflow/import` | `168-import.json` |
| `POST /api/cmd/workflow/mock` | `039-mock.json` |
| `POST /api/cmd/workflow/remove` | `158-remove.json` |
| `POST /api/cmd/workflow/save` | `108-save.json` |
| `POST /api/cmd/workflow/updateVersionName` | `150-updateVersionName.json` |
| `POST /api/groovy-script/compile` | `229-compile.json` |
| `POST /api/groovy-script/save` | `230-save.json` |
| `POST /api/script` | `225-script.json` |
| `POST /api/script/compile` | `217-compile.json` |
| `POST /api/script/draft` | `221-draft.json` |
| `POST /api/script/execute` | `219-execute.json` |
| `POST /api/script/{key}/publish` | `223-publish.json` |
| `POST /api/user/remove` | `022-remove.json` |
| `POST /api/user/save` | `013-save.json` |
| `POST /user/login` | `001-login.json` |
