# 流程模拟（Mock 测试）

流程管理员可在独立的 `/#/mock` 页面用模拟数据发起并审批流程，不污染正式流程列表；页面提供我的待办/我的已办/我的抄送/全部流程四个 Tab 与 `关闭模拟` 入口。

## Sub-features

- `mock-entry-admin` 流程设计列表 `流程模拟` 按钮（管理员可用）或直接打开 `/#/mock` 进入页面，标题 `模拟流程测试`。
- `mock-tabs` 页面包含 `我的待办`、`我的已办`、`我的抄送`、`全部流程` 四个 Tab，初始为空数据显示 `暂无数据`。
- `mock-initiate` 点击 `发起流程` 打开 `请选择发起流程`，选择流程后进入 `审批详情` 抽屉；提交后提示 `操作成功`，模拟记录出现在 `全部流程`。
- `mock-approval-records` `全部流程` 中显示模拟实例的开始节点（已办）与审批节点（待办/办理）记录，实例编码为模拟实例的编码。
- `mock-close` 页面右上 `关闭模拟` 调用清理接口并关闭窗口/标签页。
- `mock-access-control` 非流程管理员进入 `/#/mock` 被拒绝，页面显示权限错误。

## How to get to it (user POV)

- 管理员在 `流程设计` 页点击 `流程模拟` 新开标签页，或地址栏打开 `http://127.0.0.1:19090/#/mock`。
- 页面操作与待办中心一致：`发起流程` → 选择流程 → 填表 → `通过` → 选择操作人 → 确定。

## Driving it with control-flow-engine

Preconditions:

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
- **非管理员访问边界（可选，使用新 run 或切换账号）。**
  - 用 `user1/123456` 登录后打开 `http://127.0.0.1:19090/#/mock`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/mock" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Access denied" --run-id proof`

## Gotchas

- `/#/mock` 是隐藏路由，不在主导航；必须管理员身份且已登录，否则会看到 `Access denied to operation: <姓名>` 或跳回登录页。
- 模拟页的 `我的待办` 只显示当前管理员身份匹配的待办；发起时操作人填 `2`（张三）不会出现在 admin 的 `我的待办`，但会出现在 `全部流程`，便于核对。
- `关闭模拟` 会调用 `cleanMock` 后执行 `window.close()`；在无头 Chrome 中点击后页面目标可能不可达，验证时保留该入口检查但不把它作为清理步骤。
- 模拟流程使用 `mockKey` 隔离数据，不应出现在真实 `/#/todo` 的列表中；验证时要用真实待办页交叉检查。
- 模拟页同样存在右下角 `操作身份（演示）` 卡片，切换身份只影响演示会话。