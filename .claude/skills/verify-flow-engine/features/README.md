# Flow Engine 特性验证地图

> 模块 `app-pc` · 范围为桌面浏览器 · 前置见[运行说明](../SKILL.md)。

本目录是 Flow Engine 示例应用（PC 端 `app-pc`，由 `scripts/server.jar` 提供服务）用户可见行为验证的维护源。驱动应用前先读本索引，再按对应特性文件执行。

范围说明：`scripts/package.sh` 只把 `flow-frontend/apps/app-pc` 打进 jar；移动端 `app-mobile` 不在这条验证路径内。

## 执行全图

仓库根目录执行以下两条独立命令，使用隔离 Chrome 和 H2。运行前按[技能说明](../SKILL.md)安装驱动并打包。相同编号不可覆盖已有证据。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-journeys --feature all --port 19421
.claude/skills/verify-flow-engine/scripts/designer.mjs --run-id pc-designer-final --port 19461
```

按页复现时优先执行页面首条自动命令。下方 `proof` 约定用于拆分操作定位。项目其他入口见[全项目地图](../../../../.cursor/skills/verify-flow-engine/features/README.md)、[移动端](../../verify-flow-mobile/features/README.md)和[HTTP](../../verify-flow-engine-api/features/README.md)。

## Baseline preconditions

- 按 `SKILL.md` 的 Launch 执行 `cd scripts && bash package.sh` 生成 `scripts/server.jar`。
- 用新的 `run-id` 启动隔离实例（默认 `--run-id proof`、端口 `19090`，URL `http://127.0.0.1:19090`），磁盘数据库是全新的，种子数据由 `IdentityDemoInitializer` 和 `AdminInitializer` 初始化。
- 种子数据：
  - 账号：`admin/admin`（流程管理员）、`user1/123456`（张三）、`user2/123456`（李四）；全新数据库中 ID 依次为 1、2、3。
  - 流程：「身份标识验证流程」，编码 `identity-demo`，开始节点 → 审批节点（发起人指定审批人）→ 结束节点。
  - 三条已提交实例，待办分别归属：张三·默认身份、张三·department1、李四·department2。
- `user1` 登录后「我的待办」初始有 2 条记录；`admin` 的「我的待办」为空；「全部流程」初始显示 6 条记录（3 条实例的开始节点 + 审批节点记录）。
- 运行 `doctor --run-id <run-id>` 并要求全部检查通过。
- 不要驱动不是本次验证启动的实例，不要复用其他 run 的端口或数据。

## Driving conventions

- 所有命令在仓库根目录执行；`control-flow-engine` 完整路径是 `.claude/skills/verify-flow-engine/scripts/control-flow-engine`。命令按原样执行，引号、中文名称和参数不要改写。
- 手工浏览器操作走 `control-flow-engine browser ...`，服务器生命周期走 `server ...` / `down`。
- 优先用无障碍角色和可访问名称（`--role` + `--name`）；命令里的名称可以省略 Ant Design 自动插入的空格（例如快照显示 `通 过`，命令写 `--name "通过"`）。
- 同名可见元素多个时用 `--index N`（从 0 开始）；没有关联 label 的输入框用 `--name ""` 加 `--index` 区分。
- 设计器表单控件用 `browser field --label <表单label> --value <值>`（支持 input/Select/Switch）；表单项内的按钮用 `browser click-in --label <表单label> --text <按钮文案>`。
- 画布连接线加号先用 `browser hover --selector ".flow-canvas-adder" --index N` 显示，再 `browser click --selector ".flow-canvas-adder .anticon-plus-circle"` 点击；弹出层内同名节点用 `--text <名称> --within ".ant-popover:not(.ant-popover-hidden)"` 限定。
- CodeMirror 脚本编辑器用 `browser fill --selector ".ant-modal .cm-content" --value <脚本>`；文件上传用 `browser upload --path <绝对路径>`。
- 下载类点击（如 `导出流程`）加 `--download`，助手会保持 browser-level CDP 会话等待下载完成，文件写入 `${TMPDIR:-/tmp}/flow-engine-verify/<run-id>/downloads/` 并打印路径；不加该参数时 Chrome 使用默认 `~/Downloads`。
- 每个特性默认从 baseline 状态开始；会改数据的步骤在同一 run 内按顺序执行，需要干净状态时换一个新的 `run-id`。
- 页面切换或提交后先 `browser wait` 目标状态，再断言或截图，不要用固定 `sleep`。
- 通过页面按钮导航是 SPA 路由，不会整页刷新；需要重置前端状态或显示登录后的身份卡片时执行 `browser reload`。
- 证据写到 `artifacts/verify-flow-engine/<run-id>/<feature>/`，相对路径以仓库根目录为基准；清理临时实例时不得删除证据。

## Proof and skip reporting

- 捕获用户动作和结果状态，不只截最终画面；动作前后各留快照或截图。
- UI 证明至少包含一份 `browser snapshot` 文本和一张 `browser screenshot`，并能从图中辨认页面身份。
- 有副作用的结果用第二个视图复核（例如审批后看「我的已办」「全部流程」，发起后看待办列表行数）。
- 每条证据记录 run-id、URL、特性 ID 和入口。
- 路径不可达时记录尝试过的命令和未满足的前置条件；不要把跳过的入口写成已通过其他路径验证。
- 不要为了通过而删减旅程；种子数据缺前置条件时判失败并写入对应特性的 `Gotchas`。

## Feature entry contract

每个特性文件以 H1 标题和一段用户可见行为说明开头，随后严格使用四个 H2，顺序固定：

1. `Sub-features`
2. `How to get to it (user POV)`
3. `Driving it with control-flow-engine`
4. `Gotchas`

特性文件只写用户路径、稳定句柄、所需状态、命令和可观察的证明，不写实现细节。

## Features

- [登录与首页导航](./login-and-home.md) — 登录成功/失败、首页入口、未登录重定向、隐藏路由 `/mock` 的权限。
- [待办中心](./todo-center.md) — 我的待办/我的已办/我的抄送/全部流程、种子待办、办理与只读详情抽屉、身份标签展示。
- [发起流程与审批动作](./initiate-and-approve.md) — 发起流程、选择操作人、通过/拒绝审批、待办到已办的状态变化。
- [操作身份切换](./identity-switch.md) — 右下角操作身份卡片、localStorage 与请求头、跨身份列表可见性与办理留痕、切回默认身份。
- [流程设计](./workflow-design.md) — 流程列表、创建/编辑设计器、表单设计与字段、版本列表与版本另存、导入弹窗、启停确认、只读边界。
- [流程配置：基本信息与表单设计](./workflow-design-form.md) — 流程标题/备注/编码、发起人范围脚本、字段与子表、导入表单入口、保存。
- [流程配置：画布、节点与策略](./workflow-design-canvas.md) — 11 种节点添加、分支容器、节点侧栏策略脚本、按钮配置、自定义按钮、字段权限、更多参数。
- [流程配置：版本、导入导出与导出文件](./workflow-versions-io.md) — 版本另存/重命名/切换/删除、导出 JSON、导入与编码冲突、重置导入。
- [流程模拟（Mock 测试）](./workflow-mock.md) — 登录后 `/mock` 页面（服务端校验流程管理员）、模拟发起与审批、模拟记录隔离与关闭模拟。
- [审批动作与流程管理操作](./approval-actions.md) — 通过/拒绝/保存/退回/转办/委派/加签/减签、撤回/催办/重新发起、关闭、强制同步、自定义按钮。
- [复杂流程：分支、路由与特殊节点](./complex-routing-flows.md) — 条件分支配置与 yes/no 执行、并行/包容/人工分支、路由/延迟/抄送/办理/触发/子流程节点。
- [复杂流程：审批节点策略与字段权限](./complex-approval-strategies.md) — 操作人设定、多人审批策略、相同人员、超时、合并审批、撤回、重新提交、异常配置、权限开关。
- [用户管理](./user-management.md) — 用户列表、创建/编辑/删除用户、流程管理员开关与 admin 行保护。
