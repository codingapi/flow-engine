# 发起流程与审批动作

> 模块 `app-pc` · 范围为发起流程与审批动作 · 前置见[验证说明](../SKILL.md)。

用户从待办中心发起「身份标识验证流程」，为审批节点指定操作人；审批人从待办打开抽屉，执行通过或拒绝，记录从待办移入已办并能从详情复核。

## Sub-features

- `initiate-open` 点击 `发起流程` 弹出「请选择发起流程」，选择流程后打开「审批详情」抽屉。
- `initiate-submit` 填写申请事项/备注，点击 `通过`，在「请选择操作人」中填写审批人 ID 并确认，流程创建成功并生成待办。
- `approve-open` 待办行点击 `办理`，抽屉展示表单内容、流程记录与动作按钮。
- `approve-pass` 点击 `通过`，在「审批通过」弹窗填写审批意见并确定，待办消失、记录出现在我的已办与全部流程。
- `approve-reject` 点击 `拒绝`，在「审批拒绝」弹窗填写 `拒绝意见` 并确定，审批记录进入已办；当前流程按配置回到开始节点并生成一条新的开始节点待办。
- `approve-side-effects` 审批后通过「我的已办」「全部流程」复核状态与办理人身份标签。

## How to get to it (user POV)

- 首页点击 `待办中心`（或打开 `http://127.0.0.1:19090/#/todo`）。
- 点击右上角 `发起流程` → 在「请选择发起流程」弹窗点击 `身份标识验证流程` → 填写表单 → 点击 `通过` → 在「请选择操作人」填写操作人 ID → 点击 `确定`。
- 在我的待办行点击 `办理` → 点击 `通过` 或 `拒绝` → 填写审批意见 → 点击 `确定`。
- 在我的已办 / 全部流程行点击 `详情` 只读查看流程轨迹。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-initiate-and-approve --feature initiate-and-approve --port 19421
```

通过已有申请，核对已办和全部流程。重新发起一份新申请，回读表单并拒绝，按同一实例编码确认它回到开始节点。

### 分步定位

手工分步演示的前提如下。

- 本次验证启动的全新实例，`doctor --run-id proof` 通过；尚未审批或发起过流程。
- 浏览器是新的 profile；以下从登录 `user1` 开始。

- **登录 `user1` 并进入待办中心。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "待办中心" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "你有一条待办" --run-id proof`
- **打开待办抽屉。** 第一条待办是张三·department1 的种子记录。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：抽屉标题 `你有一条待办`，两个输入框分别显示 `部门一身份审批人`、`身份标识演示数据`，按钮含 `通过`、`拒绝`、`保存`、`加签`、`转办`、`退回`、`委派`、`关闭`。
- **审批通过。** 打开「审批通过」弹窗并填写意见。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：出现 `dialog "审批通过"` 与 `textbox "请输入审批意见"`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "同意-浏览器验证" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/pass-dialog.png --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 1" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "window.__flowVerify.findMatches('link','办理',false).length" --run-id proof`
  - 结果：`wait --js` 通过，`eval` 输出 `1`（待办从 2 条变成 1 条）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/after-pass-todo.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/after-pass-todo.png --run-id proof`
- **复核我的已办与全部流程。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的已办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role link --name "详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/done.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/done.png --run-id proof`
  - 结果：已办列表出现一行 `张三` + `department1` 标签、状态 `已办`、操作 `详情`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "全部流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "开始节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/all-after-pass.txt --run-id proof`
  - 结果：对应审批记录状态为 `已办`，流程轨迹包含开始节点与审批节点记录。
- **发起流程。** 回到我的待办，发起新流程并指定操作人 `2`（张三）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "你有一条待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：弹窗标题 `请选择发起流程`，出现流程按钮 `身份标识验证流程`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "身份标识验证流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：抽屉标题 `审批详情`，含 `申请事项`/`备注` 两个空输入框、按钮 `通过`/`保存`/`关闭`，流程记录含 `开始节点`、`审批节点`、`待审批人: 张三`、`结束节点`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "" --index 0 --value "浏览器验证-申请" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "" --index 1 --value "由 control-flow-engine 发起" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择操作人" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：弹窗 `请选择操作人`，包含 `审批节点 - 操作人`、输入框占位 `请输入操作人ID，多个用逗号分隔`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入操作人ID，多个用逗号分隔" --value "2" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 2" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "window.__flowVerify.findMatches('link','办理',false).length" --run-id proof`
  - 结果：`wait --js` 通过，`eval` 输出 `2`（原有 1 条待办 + 新发起 1 条待办）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/after-initiate.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/after-initiate.png --run-id proof`
- **审批拒绝。** 对待办第一行执行拒绝。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "拒绝" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批拒绝" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：弹窗 `审批拒绝`，含 `textbox "请输入审批意见"` 与 `确定`/`取消`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "不同意-浏览器验证" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批拒绝" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 2 && document.body.innerText.includes('开始节点')" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "window.__flowVerify.findMatches('link','办理',false).length" --run-id proof`
  - 结果：审批记录进入已办；待办列表仍有 2 条：原张三·默认身份审批待办，加上回退到 `开始节点` 的新待办（张三·默认身份）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/todo-after-reject.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的已办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role link --name "详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/initiate-and-approve/done-after-reject.txt --run-id proof`
  - 结果：已办列表出现该审批记录的 `已办` 行，并同时包含通过的审批记录与发起流程的开始节点记录。

## Gotchas

- 审批抽屉里的 `申请事项`、`备注` 输入框没有关联 label，可访问名称为空；必须用 `--role textbox --name ""` 配合 `--index 0/1` 按页面顺序填写。
- 全新数据库中账号 ID 依次为 admin=1、user1(张三)=2、user2(李四)=3；发起流程时填写 `2` 把待办投给张三的默认身份。
- 两个汉字的按钮在快照里显示为带空格的 `通 过`、`确 定`、`拒 绝`；命令写 `通过`、`确定`、`拒绝` 即可，助手会忽略空白匹配。
- 待办列表与审批抽屉的标题显示 `你有一条待办`；发起流程时抽屉标题是 `审批详情`，选择流程弹窗标题是 `请选择发起流程`。
- 拒绝动作的节点配置决定后续流转：当前种子流程拒绝后回到开始节点。拒绝自己发起的流程时，回退的开始节点待办落在发起人（本页查看的张三）名下，因此待办数量不会减少，而是多出一条节点为 `开始节点` 的待办；拒绝种子流程（发起人为 admin）时，回退待办落在 admin，不在 user1 的待办里。
- 通过/拒绝弹窗标题分别是 `审批通过` / `审批拒绝`；通过弹窗字段标签是 `审批意见`，拒绝弹窗字段标签是 `拒绝意见`。两个输入框在无头快照里的可访问名都可能显示为 `请输入审批意见`，沿用 `fill --role textbox --name "请输入审批意见"` 可填写。
- `通过` 的预检路径可能把选人方案直接渲染在 `审批通过` 弹窗内（标题不变，出现 `请选择操作人` 分组），旧路径则关闭意见弹窗后单独弹 `请选择操作人`；按快照区分，不假设一定是独立弹窗。
- 提交后列表不会自动切到「我的已办」，必须手动切 Tab 复核副作用；`操作成功` 提示短暂出现，紧接提交后立即 `wait`。
- 已办记录办理人列优先显示办理身份，办理身份为空时回退显示待办归属身份；因此用默认身份办理张三·department1 的待办后，已办行仍显示 `张三` + `department1`。
- 待办按记录 ID 倒序，新发起的记录排在第一行；行数断言用页面上 `办理` 链接数量，不要依赖固定编号。
- 动作按钮由种子流程节点配置决定：当前审批节点启用通过、拒绝、保存、加签、转办、退回、委派（单审批人时 `减签` 不渲染，只有顺序/合并审核且有其他待办审批人时才出现）；开始节点启用通过、保存。不要期待失败分支上未生成的动作按钮。
