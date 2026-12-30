---
name: verify-flow-engine
description: 按 Flow Engine 全项目功能地图在本机回放 PC 与移动网页、HTTP 接口、Java 引擎和前端组件，适用于版本验收、复现缺陷和检查功能地图完整性。
---

# 本地验证 Flow Engine

> 模块为整个项目 · 范围为本地示例及开发库 · 前置见[集成说明](../../../docs/Integration/quick-start.md)。

按 pstack 的 [create-verification-skill](https://github.com/cursor/plugins/tree/main/pstack/skills/create-verification-skill) 组织。[总地图](./features/README.md) 连接既有 PC、HTTP 技能和移动、开发库入口，详细操作各自维护一份。

## Launch

使用干净的检出副本。构建脚本会重新生成示例静态资源，运行前确认该目录没有本地作品。准备 Java 17、Maven、Node.js 22 或以上、pnpm、Python 3.9 或以上、Bash、curl、lsof、ps、shasum 或 sha256sum 及本机 Chrome。不要在生产服务上执行。以下命令从仓库根目录运行。

```bash
git submodule update --init --recursive
pnpm --dir flow-frontend install --frozen-lockfile
(cd scripts && bash -e package.sh)
pnpm --dir flow-frontend run build:app-mobile
npm install --no-save --no-package-lock --ignore-scripts --no-audit --no-fund playwright-core@1.57.0
```

确认构建日志为 `BUILD SUCCESS`，PC 资源在 `scripts/server.jar` 内，移动首页在 `flow-frontend/apps/app-mobile/dist/index.html`。保持示例模块 target 中的 JAR 与 scripts 的副本相同。使用环境变量 `FLOW_VERIFY_CHROME` 可指定 Chromium 可执行文件。全图使用默认的证据路径，不设置外部 JAR 或证据根目录覆盖。

## Doctor

每个浏览器场景自动检查自己启动的 Java、JAR 摘要、页面根元素、管理员登录、演示流程和 Chrome 调试目标。移动端另比对构建首页。HTTP 技能检查监听者、账号和种子待办。手动检查某个已启动的 PC 实例时，使用该实例启动命令中的编号。检查本身不修改业务数据。

```bash
.claude/skills/verify-flow-engine/scripts/control-flow-engine server start --run-id map-check --port 19420
.claude/skills/verify-flow-engine/scripts/control-flow-engine browser start --run-id map-check
.claude/skills/verify-flow-engine/scripts/control-flow-engine doctor --run-id map-check
.claude/skills/verify-flow-engine/scripts/control-flow-engine down --run-id map-check
```

## Drive

构建完成后，以下一条命令独立完成启动、检查、操作、断言、清理与汇总。重复运行时换用新的编号，保留原有证据。

```bash
.cursor/skills/verify-flow-engine/scripts/verify-map --run-id dev-map
```

每次最多并行两组。PC 待办与用户操作、设计器、移动、接口及延迟恢复默认分别使用 19421、19462、19440、19451、19453 端口。各自创建 H2 和临时目录。端口占用时不操作已有进程，可用各页命令指定空闲端口独立复现。自动回放要求前端基线提交与父仓库记录一致。检验待提交的修复时，先在该基线上暂存全部前端改动和新增测试，重新构建两个应用和示例 JAR。运行前后核对暂存区文件树，若有未暂存的已跟踪前端改动，先整理改动再执行。

- [PC](../../../.claude/skills/verify-flow-engine/features/README.md) 用 Chrome 走首页、审批、设计器和隐藏模拟入口。对照列表、收件人、重新打开的表单、导出的文件及浏览器触发的接口。
- [移动](../../../.claude/skills/verify-flow-mobile/features/README.md) 用触屏视口，从待办进入审批。可用公开接口准备前置数据，不能用它代替要验证的点击。
- [HTTP](../../../.claude/skills/verify-flow-engine-api/features/README.md) 覆盖业务控制器、登录及脚本服务。预期拒绝检查业务错误码，每个入口还应有成功调用。
- [开发库](./features/README.md#按开发能力选择) 执行测试并核对报告与受版本控制的测试文件。Java 测试中的模拟仓储与本地 HTTP 服务证据分列。

## Evidence

`artifacts/verify-map/dev-map/report.json` 记录基线提交、前端文件树 `frontendTree`、JAR 摘要、各组退出码与失败项。提交后用 `git -C flow-frontend rev-parse HEAD^{tree}` 核对发布的前端内容。查看同目录日志可追到最后一次操作。完整执行与断言全部通过分别由 `complete`、`passed` 标记。任一组失败均使总命令非零，缺少必要证据不能判定为完成。

| 证据根目录 | 内容 |
|---|---|
| `artifacts/verify-flow-engine/dev-map-pc/` | 每个场景的 result.json、instance.log、HTTP 路径、操作与结果截图、可访问性快照 |
| `artifacts/verify-flow-engine/dev-map-designer/` | summary.json 中每次操作对应的页面、地址、截图、快照和导出文件 |
| `artifacts/verify-flow-mobile/dev-map-mobile/` | results.json 与各场景 steps.jsonl、截图、快照、错误详情 |
| `artifacts/verify-flow-engine-api/dev-map-api/` | summary.json、按序号脱敏的请求及响应、清理检查 |
| `artifacts/verify-flow-engine-api/dev-map-restart/` | 重启前后的进程号、离线 H2 读取、延迟到期及审批记录 |
| `artifacts/verify-libraries/dev-map-libraries/` | suites.json 的测试文件与用例结果、Maven 日志、前端各包的 JUnit XML |

原始日志、示例表单、开发环境路径和会话数据只在本地留存。提交时使用脱敏摘要。每个功能页写明入口、操作、可观察结果与限制。出现新入口时，用 pstack 的 `maintain-verification-skill` 逐页核对源码，再实际回放。

## Cleanup

自动运行在退出前按各自的状态文件关闭本次浏览器和 Java，清理本次临时目录。保留所有 `artifacts/` 证据。强制中断时先读相关组日志，核对运行编号、JAR、端口与进程归属，再按 [PC](../../../.claude/skills/verify-flow-engine/SKILL.md#cleanup)、[移动](../../../.claude/skills/verify-flow-mobile/SKILL.md#cleanup)、[接口](../../../.claude/skills/verify-flow-engine-api/SKILL.md#cleanup) 的说明处理。禁止按进程名批量终止。

## Helpers

[verify-map](./scripts/verify-map) 负责全图调度及证据检查，命令见 Drive。[verify-libraries](./scripts/verify-libraries) 可独立核验开发库，支持 `all`、`java`、`frontend`。

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-a --scope all
```

[view-evidence](./scripts/view-evidence) 对已完整执行的运行编号生成本地网页，按功能页展示操作截图、快照、HTTP 响应和逐项测试。可在 `passed=false` 且 `complete=true` 时运行。浏览器打开生成的 `artifacts/verify-map/dev-map/index.html`，无需启动服务。移动证据目录时保留各组之间的相对路径。

```bash
.cursor/skills/verify-flow-engine/scripts/view-evidence --run-id dev-map
```
