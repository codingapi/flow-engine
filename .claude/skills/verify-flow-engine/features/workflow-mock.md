# 流程模拟（Mock 测试）

> 模块 `app-pc` · 范围为流程模拟（Mock 测试） · 前置见[验证说明](../SKILL.md)。

流程管理员登录后可在独立的 `/#/mock` 页面用模拟数据发起并审批流程，不污染正式流程列表；页面提供我的待办/我的已办/我的抄送/全部流程四个 Tab 与 `关闭模拟` 入口。

## Sub-features

- `mock-entry-admin` 流程设计列表的 `流程模拟` 按钮对所有登录用户都可见，但 `/#/mock` 的 mock 接口要求当前用户具有流程管理员角色（`isFlowManager`，示例 admin）；进入后页面标题 `模拟流程测试`。
- `mock-tabs` 页面包含 `我的待办`、`我的已办`、`我的抄送`、`全部流程` 四个 Tab，初始为空数据显示 `暂无数据`。
- `mock-initiate` 点击 `发起流程` 打开 `请选择发起流程`，选择流程后进入 `审批详情` 抽屉；提交后提示 `操作成功`，模拟记录出现在 `全部流程`。
- `mock-approval-records` `全部流程` 中显示同一条模拟实例的开始节点（已办）与审批节点（待办/办理）记录，两条记录共享同一个 `实例编码`（流程实例 ID，不是 `mockKey`）。
- `mock-close` 页面右上 `关闭模拟` 应关闭弹出窗口并使旧模拟标识失效。
- `mock-access-control` 前端没有路由守卫：非流程管理员打开 `/#/mock` 时页面内容为空，同时共享 HTTP 客户端弹出短暂错误提示 `Access denied to operation: <姓名>`。

## How to get to it (user POV)

- 登录后在 `流程设计` 页点击 `流程模拟` 新开标签页（按钮不区分角色），或地址栏打开 `http://127.0.0.1:19090/#/mock`；mock 接口只允许流程管理员调用。
- 页面操作与待办中心一致：`发起流程` → 选择流程 → 填表 → `通过` → 选择操作人 → 确定。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-workflow-mock --feature workflow-mock --port 19421
```

分别用地址栏和流程设计列表新开的标签页进入。普通用户收到权限提示。管理员核对四个空列表，先提交给张三，再给自己发起一笔并通过。关窗后正式库仍为初始记录，旧沙箱查询返回 mock.instance.notFound。

### 分步定位

手工分步演示的前提如下。

- 全新实例（`--run-id proof`），种子数据存在 `身份标识验证流程`（`identity-demo`）。
- 先用 `admin/admin` 登录；`/#/mock` 只对流程管理员开放。

- **管理员进入模拟页面。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/mock" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "模拟流程测试" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-mock/page.txt --run-id proof`
  - 结果：出现 `模拟流程测试`、四个 Tab、`发起流程`、`关闭模拟` 与 `暂无数据`。
- **在模拟页发起一条流程。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "身份标识验证流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "申请事项" --value "模拟申请" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "备注" --value "模拟备注" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择操作人" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入操作人ID，多个用逗号分隔" --value "2" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
- **用全部流程复核模拟记录。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "全部流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "开始节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-mock/all-records.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-mock/all-records.png --run-id proof`
  - 结果：列表出现同一实例编码的两条记录：开始节点（admin 已办）、审批节点（张三 待办）；正式 `/#/todo` 的 `全部流程` 不应出现该模拟实例。
- **非管理员访问边界（切换账号）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/mock" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Access denied" --run-id proof`
  - 结果：页面没有 `模拟流程测试` 标题（正文为空），错误提示以 toast 短暂出现；快照/截图需在 `wait` 后立即 capture。

## Gotchas

- `/#/mock` 是隐藏路由，不在主导航；流程设计页的 `流程模拟` 按钮对所有登录用户渲染，只有服务端 mock 接口校验 `isFlowManager`。无用户上下文时后端会跳过管理员校验，这是已知权限边界缺口。
- 非管理员进入 `/#/mock` 没有固定错误页：前端在 mock 失败后渲染 `null`，只在共享 HTTP 客户端弹出短暂 toast `Access denied to operation: <姓名>`；等待提示后要立即做证据断言。
- 模拟页的 `我的待办` 只显示当前管理员身份匹配的待办；发起时操作人填 `2`（张三）不会出现在 admin 的 `我的待办`，但会出现在 `全部流程`，便于核对。
- `关闭模拟` 不等待 `cleanMock()` 就调用 `window.close()`，且卸载清理闭包捕获的是初始空 `mockKey`，刷新或离开路由不会立即清理沙箱；沙箱靠 15 分钟空闲 TTL 回收，过期后沿用旧 `mockKey` 会报 `Mock sandbox instance not found or expired`。验证时保留该入口检查但不把它作为清理步骤，建议用新 run 做 mock 验证。
- 模拟流程只隔离记录/待办/版本/运行时等沙箱数据，流程定义和操作人来自真实数据；模拟记录不应出现在真实 `/#/todo` 的列表中，验证时要用真实待办页交叉检查。
- 模拟页同样存在右下角 `操作身份（演示）` 卡片，切换身份只影响请求头中的操作身份上下文。
- 脚本变量选择器暴露 `request.isMock()`，可用于在脚本里区分模拟与正式实例。
