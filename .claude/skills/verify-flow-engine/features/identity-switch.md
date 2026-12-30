# 操作身份切换

> 模块 `app-pc` · 范围为操作身份切换 · 前置见[验证说明](../SKILL.md)。

右下角「操作身份（演示）」卡片让同一用户在运行期切换当前操作身份（默认身份 / department1 / department2），身份写入请求头用于脚本上下文与操作留痕，但不改变待办列表的可见范围。

## Sub-features

- `identity-card-visible` 登录后整页加载非登录路由时，右下角出现「操作身份（演示）」卡片与当前身份标签。
- `identity-switch-set` 在输入框填写 `department1` 并点击 `切换`，页面刷新后 localStorage 写入 `flow_operator_identity=department1`，当前身份标签变为 `department1`。
- `identity-cross-list` 切换身份后「我的待办」仍按人员跨身份展示（默认 USER_ONLY 模式），列表条目不因身份变化而隐藏。
- `identity-handle-record` 以 `department1` 身份办理原本归属「默认身份」的待办，已办记录的办理人身份标签为 `department1`。
- `identity-reset-default` 清空输入框并再次点击 `切换`，页面刷新后 localStorage 为 `""`，当前身份恢复 `默认身份`。

## How to get to it (user POV)

- 登录任意非登录页面后，右下角悬浮卡片 `操作身份（演示）`。
- 卡片包含：`当前身份` 标签、身份输入框（占位提示 `如 department1`，可选项 默认身份 / 部门1（department1）/ 部门2（department2））、`切换` 按钮。
- 修改输入框内容后 `切换` 按钮才可点击；点击后页面整页刷新。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-identity-switch --feature identity-switch --port 19421
```

切到 department2，再切到 department1。记录默认身份行的编号，办理后同时核对请求头 X-Operator-Identity、原记录编号、已办身份和切回默认身份的存储值。

### 分步定位

手工分步演示的前提如下。

- 全新实例，`doctor --run-id proof` 通过，种子待办为 2 条（张三·department1 在前，张三·默认身份 在后）。
- `user1` 已登录并位于 `#/todo`；以下从登录后开始。

- **登录并显示身份卡片。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "待办中心" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作身份（演示）" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：快照出现 `combobox ""`、`button "切 换" [disabled]`，文本区包含 `当前身份`、`默认身份`、`如 department1`。
- **切换到 department1。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role combobox --name "" --value department1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：`切换` 按钮不再带 `[disabled]`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "切换" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作身份（演示）" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "localStorage.getItem('flow_operator_identity')" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/identity-switch/department1.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/identity-switch/department1.png --run-id proof`
  - 结果：输出 `department1`；快照出现 `combobox "" = "department1"`，卡片当前身份为 `department1`，`切换` 再次 `[disabled]`。
- **确认列表跨身份可见。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "你有一条待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：仍然有 2 个 `办理` 链接，两行身份标签分别为 `department1` 与 `默认身份`（切换身份不改变列表范围）。
- **以 department1 办理默认身份待办。** 先看快照确认行顺序：`默认身份` 那条在第二位时使用 `--index 1`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：抽屉表单值应为 `默认身份审批人`、`身份标识演示数据`（若顺序不同，退回上一步快照重新确认索引）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "以 department1 身份办理" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的已办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role link --name "详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/identity-switch/done-department1.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/identity-switch/done-department1.png --run-id proof`
  - 结果：已办行办理人显示 `张三` + `department1` 标签、状态 `已办`；该条待办原本归属 `默认身份`。
- **切回默认身份。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role combobox --name "" --value "" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：`切换` 按钮恢复可点击。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "切换" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作身份（演示）" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "JSON.stringify({identity: localStorage.getItem('flow_operator_identity')})" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/identity-switch/default.txt --run-id proof`
  - 结果：输出 `{"identity":""}`；快照卡片当前身份为 `默认身份`，`切换` 为 `[disabled]`。

## Gotchas

- 卡片只在整页加载且 URL hash 不以 `#/login` 开头的页面渲染。通过页面按钮从登录页进入业务页是 SPA 导航，卡片可能不出现；执行 `browser reload` 后再断言。
- 身份输入框是 AutoComplete，角色为 `combobox` 且没有可访问名称；页面上分页的 `combobox "页码"` 有名称，用 `--name ""` 才会命中身份输入框。
- 占位提示文案 `如 department1` 会出现在可见文本里，`wait --text "department1"` 不可靠；用 `localStorage` 值或快照里的 `当前身份` 区块判断。
- 点击 `切换` 会立刻 `window.location.reload()`；命令返回后页面正在刷新，下一步先 `wait` 卡片文本或 `localStorage`。
- 切回默认身份是把输入框填成空字符串再点 `切换`；localStorage 存的是 `""` 而不是删除该键。
- 默认模式是 `USER_ONLY`（issue #297）：列表按人员跨身份查询，身份只改变脚本上下文与留痕（`createOperatorIdentity` / `handleOperatorIdentity`），不改变列表可见范围。要验证 `STRICT` 隔离语义，需要在启动时额外传 `--codingapi.flow.identity.match-mode=STRICT`（当前 `control-flow-engine server start` 不透传该参数，需手工启动 jar）。
- 办理人列是「人员名 + 身份 Tag」组合；空身份显示 `默认身份`；已办记录的办理身份为空时回退显示归属身份。`我的抄送`、`全部流程` 列表的办理人列同样展示人员和身份 Tag。
- 卡片输入框是 AutoComplete，不做格式校验，任意输入都会写入 localStorage 并随后续请求发送；验证切换请使用 `department1`、`department2` 这类合法身份值。
- 种子账号（张三 / 李四）与 `identity-demo` 流程由 `IdentityDemoInitializer` 在全新实例启动时创建（`flow.example.identity-demo-enabled=false` 可关闭）；关闭或复用数据目录时本文件的两条待办前置条件不成立。
