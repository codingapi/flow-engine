# Flow Engine 本地验收记录

> 模块为示例应用和开发库 · 范围为[全项目功能地图](../features/README.md) · 复跑前按[技能说明](../SKILL.md)构建。

2026 年 12 月 30 日在本机重新执行 39 页功能地图，全部通过。全量命令退出码为 0，[原始汇总](./report.json)为 `complete=true`、`passed=true`。对照[修复前的验收记录](https://github.com/codingapi/flow-engine/blob/206952cd326c2af57b039e9f87443a72f2644704/.cursor/skills/verify-flow-engine/evidence/README.md)，原来的 4 项移动操作失败和 2 项显示问题均已复验。

| 范围 | 核验情况 |
|---|---|
| PC 13 页 | 19 个独立场景及 6 页设计器操作。分别核对 164 和 114 组浏览器截图与可访问性快照。 |
| 移动 8 页 | 本机 Chrome 触屏模式执行 22 个场景，全部通过，保留 121 组截图与快照。 |
| HTTP 12 页 | 55 个入口各有成功响应。接口组共 237 次请求，含 12 次有意触发的拒绝，逐次校验业务错误码。 |
| 开发库 6 页 | Java 144 个测试文件共 690 项，前端 67 个测试文件共 358 项。合计 1,048 项全部通过，无跳过。 |

独立执行[延迟恢复核验](../features/workflow.md)，停机期间到期的任务重启后只生成一条审批待办。办结后 H2 任务表归零。该组单独发出 25 次请求，未重复计入接口组。

## 六项修复的复验依据

| 功能 | 浏览器操作与复核 | 本轮证据 |
|---|---|---|
| [退回](../../../../.claude/skills/verify-flow-mobile/features/routing.md) | 张三选择开始节点并填写意见。请求中的 `backNodeId` 为字符串，审批成功。原记录转为已办，管理员收到同一实例的开始节点待办。 | `routing/back` |
| [催办](../../../../.claude/skills/verify-flow-mobile/features/management.md) | 发起人先取消再确认。取消不发请求，确认只发送一次催办命令并成功，原待办继续保留。 | `management/urge` |
| [撤回](../../../../.claude/skills/verify-flow-mobile/features/management.md) | 先取消再确认。只发出一次撤回命令，下游待办消失，开始节点重新回到发起人。 | `management/revoke` |
| [重新发起](../../../../.claude/skills/verify-flow-mobile/features/management.md) | 管理员从已办和全部流程进入已完成的记录，两处均显示按钮。确认后检查新实例、新待办和复制的表单，旧实例仍为已完成。 | `management/reissue` |
| [合并列表日期](../../../../.claude/skills/verify-flow-mobile/features/decisions.md) | 将每条的接口时间转换为本地年月日和时分秒，逐条和批量两种列表均一致。固定日期用例另用 3 月 27 日区分月与日。 | `decisions/merged` |
| [设计器超时](../../../../.claude/skills/verify-flow-engine/features/complex-approval-strategies.md) | 默认 1440 分钟，输入 30 分钟，保存响应为 1800000 毫秒，重开仍显示 30。另核对导出文件的两个版本均保留自动提醒。两条分支的待办截止时间均比创建时间晚 1,800,000 毫秒。 | `summary.json` 中的 `timeout` 及策略截图 |

移动端各子目录位于 `artifacts/verify-flow-mobile/six-fixes-mobile/`，可打开 `steps.jsonl`、截图及同名快照。设计器证据位于 `artifacts/verify-flow-engine/six-fixes-designer/`。共保留 399 组截图与快照。原始表单、会话数据和本机路径仅在本地留存。

## 基线与范围

- 父仓库基线 `206952cd`，前端基线 `b65b7d4b` 与当时前端 `dev` 的 `3d190fbe` 文件树相同。为先验收再提交，基于父仓库指定的前端版本暂存修复并构建。[前端修复提交](https://github.com/codingapi/flow-frontend/commit/63cb0bbd00a7903278da13bd2723a142967159af)与验收时的文件树一致，均为 `24608deee57587274cc9d67762bf34a28bdd1f6d`，可用 `git -C flow-frontend rev-parse HEAD^{tree}` 比对。原始报告的 `frontend` 是验证开始时的基线，`frontendTree` 表示待提交内容。
- 环境为 macOS、Java 17、Node.js 24、本机 Chrome 159 和独立 H2。移动网页使用 390 × 844 触屏视口。未测试实体手机、生产数据库或外部通知送达。超时核验检查实际待办截止时间，未等待 30 分钟触发提醒。延迟恢复使用正常停机和单实例重启。
- 地图共 220 个子功能条目，其中 PC 123 个、移动 22 个、接口 54 个、开发库 21 个。按功能页使用自动命令执行，连续操作可同时覆盖多个条目。手工分步指令供定位。子流程重置由 PC 检查权限，HTTP 完成实际重置并回读。额外对四个改动包的源码和测试分别执行 TypeScript 检查，八项均通过。

## 全量复跑

```bash
.cursor/skills/verify-flow-engine/scripts/verify-map --run-id six-fixes
.cursor/skills/verify-flow-engine/scripts/view-evidence --run-id six-fixes
```

重复执行请更换两条命令中的运行编号。按[证据说明](../SKILL.md#evidence)查看 `artifacts/verify-map/six-fixes/index.html` 和同目录报告。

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
| [复杂流程：审批节点策略与字段权限](../../../../.claude/skills/verify-flow-engine/features/complex-approval-strategies.md) | 通过 | 17 组设计器截图与快照 |
| [用户管理](../../../../.claude/skills/verify-flow-engine/features/user-management.md) | 通过 | 1 个场景，7 组截图与快照 |

## 移动浏览器

| 功能页 | 验证结果 | 证据 |
|---|---|---|
| [登录与操作身份](../../../../.claude/skills/verify-flow-mobile/features/access.md) | 通过 | 2/2 个场景通过，14 组截图与快照 |
| [待办中心与抄送详情](../../../../.claude/skills/verify-flow-mobile/features/inbox.md) | 通过 | 2/2 个场景通过，9 组截图与快照 |
| [表单保存与审批](../../../../.claude/skills/verify-flow-mobile/features/approval.md) | 通过 | 3/3 个场景通过，15 组截图与快照 |
| [转办、委派、退回与加减签](../../../../.claude/skills/verify-flow-mobile/features/routing.md) | 通过 | 5/5 个场景通过，25 组截图与快照 |
| [表单类型与自定义按钮](../../../../.claude/skills/verify-flow-mobile/features/configuration.md) | 通过 | 2/2 个场景通过，8 组截图与快照 |
| [签名、分支选人与合并审批](../../../../.claude/skills/verify-flow-mobile/features/decisions.md) | 通过 | 3/3 个场景通过，18 组截图与快照 |
| [或签与父子流程记录](../../../../.claude/skills/verify-flow-mobile/features/history.md) | 通过 | 2/2 个场景通过，15 组截图与快照 |
| [催办、撤回与重新发起](../../../../.claude/skills/verify-flow-mobile/features/management.md) | 通过 | 3/3 个场景通过，17 组截图与快照 |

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
| [前端组件与审批交互](../features/components.md) | 通过 | 67 个测试文件，358 个用例 |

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
| `GET /api/script/{key}` | `222-dN95ey2STdp021fOEx.json` |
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
