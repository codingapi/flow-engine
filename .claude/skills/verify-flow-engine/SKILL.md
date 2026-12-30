---
name: verify-flow-engine
description: 打包并启动 Flow Engine 示例应用（scripts/package.sh -> scripts/server.jar），通过无头 Chrome 驱动 PC 端页面验证用户可见行为。当需要端到端验证本仓库功能、复现浏览器问题或按特性地图回归时使用。
---

# 验证 Flow Engine

本技能把仓库自带的打包与浏览器测试路径固化下来：用 `scripts/package.sh` 生成 `scripts/server.jar`，在隔离目录启动示例应用，用无头 Chrome 走真实用户路径，留存证据，最后只清理本次启动的进程与临时文件。

只覆盖 `scripts/package.sh` 打包进 jar 的 PC 端 `app-pc`。`flow-frontend/apps/app-mobile` 不在 jar 中，不能通过这条路径验证。

## Launch

自动回放依赖本机 Chrome、Node.js 22 或以上和 Playwright Core。在仓库根目录执行，使用当前代码构建 PC 示例包。首次准备可按[完整启动说明](../../../.cursor/skills/verify-flow-engine/SKILL.md#launch)同时构建移动页面。

```bash
npm install --no-save --no-package-lock --ignore-scripts --no-audit --no-fund playwright-core@1.57.0
```

自动回放会自行执行启动、体检与关闭。使用下方手工路径定位某一步时才需要单独启动服务和浏览器。

以下命令都在仓库根目录执行。`<run-id>` 用具体值（下文示例统一用 `proof`）；不同 `run-id` 拥有独立临时目录、H2 数据库、Chrome profile 和端口，可并行运行。

**1. 打包 jar**

```bash
cd scripts && bash package.sh
```

注意：

- `scripts/package.sh` 没有可执行权限，必须用 `bash package.sh`，且必须在 `scripts/` 目录内执行（脚本内部依赖相对路径 `../flow-frontend`）。
- 脚本没有 `set -e`，命令返回 0 不代表每步成功。需要核对日志末尾出现 `BUILD SUCCESS`，且 `scripts/server.jar` 已更新。需要抓日志时：

```bash
cd scripts && bash package.sh > /tmp/flow-engine-package.log 2>&1; echo "EXIT=$?"; tail -15 /tmp/flow-engine-package.log
```

- 打包内容：`flow-frontend` 执行 `pnpm i`、`pnpm run build`、`pnpm run build:app-pc`，把 `apps/app-pc/dist/*` 复制到 `flow-engine-example/src/main/resources/static/`，再执行 `mvn clean package -DskipTests`，最后复制到 `scripts/server.jar`。需要 Java 17、pnpm、mvn。前端构建有缓存，热环境通常 10 秒左右，冷环境需要数分钟。

**2. 启动隔离实例**

```bash
.claude/skills/verify-flow-engine/scripts/control-flow-engine server start --run-id proof
```

- 状态、H2 数据库文件 `./example.db`、`server.log` 都落在 `${TMPDIR:-/tmp}/flow-engine-verify/proof`，不会污染仓库根目录。
- 默认端口 `19090`；并行运行或端口被占用时追加 `--port <空闲端口>`。端口冲突会直接失败并提示，不会复用别人的实例。
- “就绪”指：GET `/` 返回 200 且包含 `id="root"`，`admin/admin` 登录成功，且演示数据已初始化（`/api/query/workflow/options` 可见 `identity-demo`）。
- 启动时会写入演示数据：内置账号 `admin/admin`（流程管理员）、`user1/123456`（张三）、`user2/123456`（李四）；流程「身份标识验证流程」（编码 `identity-demo`）；三条已提交实例，分别待办给 张三·默认身份、张三·department1、李四·department2。
- 启动失败时会自动停掉刚拉起的进程并打印 `server.log` 末尾内容。`--jar` 可指向其他 jar（默认 `scripts/server.jar`），`--timeout` 调整就绪等待（默认 120000ms）。
- 只停服务：`server stop --run-id proof`。

**3. 启动浏览器**

```bash
.claude/skills/verify-flow-engine/scripts/control-flow-engine browser start --run-id proof
```

- 自动寻找本机 Chrome/Chromium（可用 `FLOW_VERIFY_CHROME` 指定），以 `--headless=new` + 远程调试模式启动，窗口 1440x900，profile 位于临时目录。
- 浏览器页面会一直保持到 `browser stop` 或 `down`；后续每个 `browser` 命令重新连接同一个页面。

## Doctor

```bash
.claude/skills/verify-flow-engine/scripts/control-flow-engine doctor --run-id proof
```

只读检查，任何时候都可以重复执行。全部输出 `ok` 才算可驱动：

- `state`：run 状态文件存在。
- `jar`：记录的 jar 仍存在且 sha256 与启动时一致（防止验证途中 jar 被重新打包）。
- `server process`：记录的 Java 进程存活。
- `frontend index`：GET `/` 返回 200 且包含 `#root`。
- `login admin/admin`：登录接口签发 token。
- `demo seed`：工作流选项包含 `identity-demo`。
- `browser`：Chrome 进程存活且 CDP 页面目标可达。

任何一项失败，先修好再驱动；不要对未通过 doctor 的实例取证。

## Drive

自动回放从仓库根目录执行。每次换用新的运行编号，任一断言失败返回非零。入口覆盖见[功能地图](./features/README.md)。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-journeys --feature all --port 19421
.claude/skills/verify-flow-engine/scripts/designer.mjs --run-id pc-designer-final --port 19461
```

`pc.mjs` 按场景创建独立实例，保存 `artifacts/verify-flow-engine/pc-journeys/<场景>/result.json`、HTTP 路径、截图及可访问性快照。`designer.mjs` 按用户创建、编辑、导入和执行的顺序复用设计，在 `artifacts/verify-flow-engine/pc-designer-final/summary.json` 列出操作。二者均连接本次助手启动的 Chrome。以下是手工分步指令。

驱动助手是零依赖 Node 脚本，通过 Chrome DevTools Protocol 操作真实页面：

- 选择器使用无障碍 `role` + 可访问名称 `name`，名称优先取 `aria-label`/`aria-labelledby`/`label for`/`placeholder`/`title`/`alt`/按钮和链接文本。
- `--name` 先做精确匹配，再忽略大小写，再忽略空白：Ant Design 会给两个汉字的按钮加空格（快照里是 `button "通 过"`），命令里写 `--name "通过"` 也能命中。
- `--partial` 允许子串匹配；同名可见元素多个时用 `--index N`（默认 0，按 DOM 顺序）；`--text` 按可见文本点击，优先交互元素。
- `fill` 支持 `input`/`textarea`/`select`/`contenteditable`，会触发 React 的 `input`/`change`。没有关联 label 的输入框可访问名称为空，用 `--name ""` 并按 `--index` 区分（审批面板里的表单字段就是这种情况）。
- `press` 支持 `Enter`、`Tab`、`Escape`、`Backspace`。
- `wait` 轮询页面文本或 `role/name`，默认超时 15000ms；切换 Tab、提交动作、打开抽屉后等待目标状态出现，不要用固定 `sleep`。
- `eval` 用于只读断言（`localStorage`、`location.href` 等），执行前会自动注入页面助手，可用 `window.__flowVerify.findMatches(role, name, partial)` 只统计可见元素；不要把 `eval` 当作绕过 UI 的快捷操作路径。
- `navigate` 到仅 hash 不同的 URL 可能是同文档跳转，不会重新加载应用；需要完整刷新（例如清空 token 后重新初始化，或让登录后的身份卡片出现）时用 `reload`。
- 命令一览（完整参数见 `scripts/control-flow-engine.mjs` 文件头）：

| 命令 | 用途 |
|------|------|
| `browser navigate --url <URL>` | 打开 URL 并等待文档就绪 |
| `browser reload` | 整页刷新并等待就绪 |
| `browser snapshot [--path <文件>]` | 输出无障碍元素列表 + `[text]` 可见文本，可同时落盘 |
| `browser click --role R --name N [--index N] [--partial] [--download]` | 按角色与名称点击；或 `--text T [--within CSS]` 按文本点击；或 `--selector CSS [--index N]` 按 CSS 点击；`--download` 等下载完成并打印落盘路径 |
| `browser hover --selector CSS [--index N]` | 触发元素悬停（画布连接线加号等） |
| `browser field --label L --value V [--index N]` | 按表单项 label 填写 input/Select/Switch |
| `browser click-in --label L --text T [--index N]` | 点击表单项内的按钮/链接 |
| `browser fill --role R --name N --value V [--index N]` | 填写输入框；也可 `--selector CSS --value V` 定位 CodeMirror 等控件 |
| `browser upload --path FILE [--index N]` | 给第 N 个 file input 设置文件 |
| `browser wheel --delta-y N [--delta-x N] [--selector CSS]` | 在画布上滚轮平移 |
| `browser press --key K` | 按键 |
| `browser wait --text T [--absent]` / `browser wait --role R --name N [--absent]` | 等待可见状态出现，或配合 `--absent` 等待其消失 |
| `browser wait --js <表达式> [--timeout MS]` | 等待页面 JS 表达式为真（例如可见行数断言） |
| `browser eval --js <表达式>` | 在页面上下文求值并打印结果 |
| `browser screenshot --path <文件>` | 截图 PNG |
| `browser url` | 打印当前页面 URL |
| `browser stop` / `server stop` / `down` | 停止浏览器 / 服务 / 全部并清理临时目录 |

常用前缀写法（单行执行，避免依赖 shell 状态）：

```bash
.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof
```

页面入口全部是 hash 路由：`/#/login`、`/#/`、`/#/todo`、`/#/design`、`/#/user`，隐藏路由 `/#/mock`。先读 [`features/README.md`](./features/README.md) 与对应特性文件，再开始驱动。

## Evidence

证据标准：

- 走真实用户路径：登录表单、页面按钮、弹窗、列表刷新。不要用直连 API 或测试专用端点替代可见交互。
- 同时记录“动作”和“结果状态”：动作前快照/截图、动作后快照/截图，并等待结果状态出现。
- 用另一个视图核对副作用：例如审批通过后，待办列表少一行，同时「我的已办」和「全部流程」出现对应记录与状态；发起流程后待办列表出现新记录。
- 只靠成功提示（如 `操作成功`）不算证明。
- 每个证据记录 run-id、URL、特性 ID 和入口。
- 证据统一放在 `artifacts/verify-flow-engine/<run-id>/<feature>/`（仓库已 gitignore）。`browser snapshot --path` 与 `browser screenshot --path` 的相对路径以仓库根目录为基准，会自动创建目录。
- 证据文件在 `down` 之后必须仍然存在。
- 种子数据缺少某个旅程的前置条件时，如实报告失败原因并写入对应特性文件的 `Gotchas`；不要为了通过而删减旅程步骤。

## Cleanup

```bash
.claude/skills/verify-flow-engine/scripts/control-flow-engine down --run-id proof
```

- 只停止状态文件里记录的 PID（浏览器与服务各自独立进程组），不按进程名查杀，不碰其他 run 或用户自己的进程。
- 删除本次临时目录（含 H2 数据库、Chrome profile、日志），保留 `artifacts/verify-flow-engine/<run-id>/` 证据。
- 清理后确认证据仍在：`ls artifacts/verify-flow-engine/proof`。
- 失败的重试同样要执行 `down`，避免遗留进程和端口。`down` 可重复执行。

## Helpers

- [pc.mjs](./scripts/pc.mjs) 自动验证账号、审批、身份、管理操作及沙箱。具体单页命令见各功能页。
- [designer.mjs](./scripts/designer.mjs) 验证设计器、版本与复杂流程。两条完整命令见 Drive。

- `.claude/skills/verify-flow-engine/scripts/control-flow-engine` — Bash 包装入口，调用同目录的 Node 实现。
- `.claude/skills/verify-flow-engine/scripts/control-flow-engine.mjs` — 全部命令实现（Node >= 22，使用内置 `WebSocket`/`fetch`，无第三方依赖）。
- 环境变量：`FLOW_VERIFY_CHROME`（浏览器可执行文件）、`FLOW_VERIFY_SCRATCH_ROOT`（临时目录根，默认系统临时目录下 `flow-engine-verify`）、`FLOW_VERIFY_ARTIFACTS_ROOT`（证据根目录，默认 `artifacts/verify-flow-engine`）、`FLOW_VERIFY_RUN_ID`（默认 `default`，命令也可用 `--run-id`）。
- 运行状态：`${FLOW_VERIFY_SCRATCH_ROOT}/<run-id>/state.json`，保存端口、PID、jar 路径与 sha256、浏览器调试端口等；`down` 时一并删除。

## Feature map

特性地图入口：[`features/README.md`](./features/README.md)。

- [登录与首页导航](./features/login-and-home.md)
- [待办中心](./features/todo-center.md)
- [发起流程与审批动作](./features/initiate-and-approve.md)
- [操作身份切换](./features/identity-switch.md)
- [流程设计](./features/workflow-design.md)
- [流程配置：基本信息与表单设计](./features/workflow-design-form.md)
- [流程配置：画布、节点与策略](./features/workflow-design-canvas.md)
- [流程配置：版本、导入导出与导出文件](./features/workflow-versions-io.md)
- [流程模拟（Mock 测试）](./features/workflow-mock.md)
- [审批动作与流程管理操作](./features/approval-actions.md)
- [复杂流程：分支、路由与特殊节点](./features/complex-routing-flows.md)
- [复杂流程：审批节点策略与字段权限](./features/complex-approval-strategies.md)
- [用户管理](./features/user-management.md)

页面改版、标签文案调整或种子数据变化后，先更新对应特性文件的命令与期望，再跑证明；特性文件的结构固定为四个 H2：`Sub-features`、`How to get to it (user POV)`、`Driving it with control-flow-engine`、`Gotchas`。
