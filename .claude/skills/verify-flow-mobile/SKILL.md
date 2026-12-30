---
name: verify-flow-mobile
description: 在本机 Chrome 触屏视口验证 Flow Engine 移动示例的登录、身份、待办、审批、人员变更、流程记录和管理动作。移动页面变更或核验端到端行为时使用。
---

# 移动端验证

> 模块 `app-mobile` · 范围为本机 Chrome 网页 · 前置 [示例服务打包](../verify-flow-engine/SKILL.md#launch)

## Launch

先在干净副本按前置文档构建前端库和 `scripts/server.jar`，确认 Maven 构建成功。使用本机 Java、Node.js、pnpm、Google Chrome，以下命令均从仓库根目录执行。

```bash
pnpm --dir flow-frontend run build:app-mobile
npm install --no-save --no-package-lock --ignore-scripts playwright-core@1.57.0
.claude/skills/verify-flow-mobile/scripts/mobile.mjs --run-id mobile-all --feature all --port 19440
```

一次执行包括启动、体检、按[功能地图](./features/README.md)触屏操作、取证和清理。助手把 `SPRING_WEB_RESOURCES_STATIC_LOCATIONS` 指向 `flow-frontend/apps/app-mobile/dist/`，只在本次子进程生效。程序监听本机回环地址，H2 文件、Chrome 配置和调试端口相互隔离。并行时指定不同的运行编号和空闲服务端口。

## Doctor

```bash
.claude/skills/verify-flow-mobile/scripts/mobile.mjs --run-id mobile-health --feature doctor --port 19440
```

上述命令仅启动新实例并做体检，随即清理。正式验证自动对自己的实例做同样的检查。先检查进程、jar 摘要、管理员登录、演示流程和 Chrome 调试连接，再逐字比对服务器首页和移动端构建产物的 `index.html`。任一场景异常后先重做体检，体检失败即中止，避免继续驱动损坏的实例。

## Drive

从[功能索引](./features/README.md)选择分组，每页给出独立命令。浏览器视口为 390 × 844，启用触屏，每个场景使用新的浏览器上下文。入口为首页「登陆界面」和「待办中心」。路由 `/#/approval` 依赖列表传入的记录信息，需要点列表行进入。

移动示例没有新建流程和设计器入口。助手经示例服务的公开设计、发起和提交接口准备所需流程，按实例编码定位。核验动作由浏览器触发，监听真实网络响应，经另一个列表、重开表单或回查接口核对结果。禁止替用户界面补发失败的动作。

## Evidence

证据位于 `artifacts/verify-flow-mobile/<run-id>/`，运行编号不可复用。

| 相对路径 | 用途 |
|---|---|
| `lifecycle.log` | 启动、体检与进程清理输出 |
| `results.json` | 实例地址、jar 摘要、逐场景判定和失败原因 |
| `分组/场景/steps.jsonl` | 触屏动作、页面地址、请求路径、身份和状态复核 |
| `分组/场景/*.png`、`*.txt` | 同名截图与无障碍快照，出错时另存 `error.txt` |

以退出码和逐场景断言为准。失败场景保留错误，其他场景继续验证。命令异常中断或缺少预期场景时，不可据已有的部分结果宣称整组通过。

## Cleanup

助手通过 `finally` 关闭自己的 Chrome 与服务，删除临时数据库、配置和日志，再核对成功场景的截图和快照仍存在。意外强行中断时，先从 `lifecycle.log` 找本次 `server.log` 路径，核实同目录 `state.json` 的进程、端口、运行编号与启动时间，使用该临时根和编号调用 [PC 助手的清理命令](../verify-flow-engine/SKILL.md#cleanup)。禁止按进程名称批量停止。

## Helpers

唯一入口为 [mobile.mjs](./scripts/mobile.mjs)，复用 [control-flow-engine](../verify-flow-engine/scripts/control-flow-engine) 管理服务和浏览器。可通过 `FLOW_VERIFY_CHROME` 指定 Chrome。全量与分组模式都从空库执行，详细命令见各功能页。
