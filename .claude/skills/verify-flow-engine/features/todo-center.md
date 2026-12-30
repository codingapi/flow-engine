# 待办中心

> 模块 `app-pc` · 范围为待办中心 · 前置见[验证说明](../SKILL.md)。

待办中心聚合「我的待办 / 我的已办 / 我的抄送 / 全部流程」四个列表，提供发起流程入口，并从记录行打开可办理或只读查看的流程抽屉。

## Sub-features

- `todo-list-seed` `user1` 在「我的待办」看到两条种子待办：张三·department1 与 张三·默认身份；`admin` 的待办为空。
- `todo-tabs` 四个 Tab 切换，分别加载待办、已办、抄送、全部流程列表。
- `todo-open-approval` 待办行点击 `办理` 打开抽屉，标题为待办标题，包含流程表单、流程记录与可执行动作按钮。
- `todo-detail-readonly` 已办/抄送/全部流程行点击 `详情` 打开只读抽屉，隐藏节点下发的审批动作按钮（通过/拒绝/保存等），保留 `关闭`；固定入口仍按状态出现，例如流程管理员对正常结束流程可能看到 `重新发起`，自己已办且流程未结束可能看到 `撤回`/`催办`。
- `todo-identity-tags` 「办理人」列按「姓名 + 身份标签」展示；空身份显示 `默认身份`，已办记录优先显示实际办理身份。
- `todo-all-records` 「全部流程」同时展示开始节点与审批节点记录，包含编号、实例编码、读取状态与待办/已办状态；流程管理员在运行中（`flowState=0`）行还会看到 `同步流程` 链接。
- `todo-notify-empty` 种子数据下「我的抄送」为空，显示 `暂无数据`。

## How to get to it (user POV)

- 首页点击 `待办中心`，或直接打开 `http://127.0.0.1:19090/#/todo`。
- 顶部 Tab：`我的待办`、`我的已办`、`我的抄送`、`全部流程`；右上角按钮 `发起流程`。
- 待办行操作列：`办理`；已办/抄送/全部流程行操作列：`详情`，流程管理员在「全部流程」的运行中行还会看到 `同步流程`。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-todo-center --feature todo-center --port 19421
```

先看管理员空列表，再登录张三，核对跨身份待办、抄送空状态和只读详情。关闭后重新办理一条，再进已办复核。非空抄送在[审批进阶场景](./approval-actions.md)的 action-custom 中验证。

### 分步定位

手工分步演示的前提如下。

- 当前 run 为全新实例，`doctor --run-id proof` 通过，且尚未执行审批或发起流程。
- 如未登录 `user1`，先按登录特性完成登录；以下从 `#/todo` 开始。

- **登录并进入待办中心（含身份卡片）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "待办中心" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
- **种子待办。** 确认两条待办与身份标签。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "你有一条待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/todo-center/todo-list.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/todo-center/todo-list.png --run-id proof`
  - 结果：两个 `办理` 链接；表格两行均为 `你有一条待办`、节点 `审批节点`、办理人 `张三`，身份标签分别是 `department1` 与 `默认身份`（新记录在前）。
- **切换我的抄送。** 查看空状态。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的抄送" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "暂无数据" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
- **切换全部流程并只读详情。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "全部流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "开始节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：初始 6 条记录（3 条实例各有开始节点与审批节点记录），6 个 `详情` 链接，状态包含 `待办` 与 `已办`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/todo-center/all-detail.txt --run-id proof`
  - 结果：抽屉出现 `heading "你有一条待办"`、`heading "流程记录"`，操作按钮只有 `关闭`，没有 `通过`/`拒绝`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
- **办理抽屉入口。** 回到我的待办打开一条记录（只读查看，不提交动作）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "你有一条待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：抽屉出现 `通过`、`拒绝`、`保存`、`加签`、`转办`、`退回`、`委派`、`关闭` 按钮，以及 `申请事项`/`备注` 两个输入框和 `流程记录`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
- **我的已办（审批后复核）。** 继续办理第一条记录，再进入已办。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "审批核验" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "我的已办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role link --name "详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/todo-center/done.txt --run-id proof`
  - 结果：出现 `已办` 状态行、`详情` 链接，办理人显示 `张三` 与实际办理身份标签。

## Gotchas

- 列表「流程名称」列显示的是 `你有一条待办`（节点标题脚本默认文案），不是流程定义名 `身份标识验证流程`；断言用办理人、身份标签、状态和行数。
- 待办按记录 ID 倒序：同一个人两条种子待办中，`department1` 那条在前，`默认身份` 那条在后。不要写死编号或实例编码。
- `admin` 的「我的待办」为空；必须用 `user1` 才能看到两条种子待办。
- 「全部流程」把开始节点与审批节点记录都列出来，同一实例会占多行；初始 6 行。
- 分页控件也会出现在快照中（`link "1"`、`combobox "页码"`、无名 combobox），不是业务记录或身份输入框。
- `详情` 抽屉为只读模式，不展示节点审批动作；对种子数据正常结束/未结束的普通用户记录通常只有 `关闭`，但流程管理员的已完成流程会额外出现 `重新发起`，自己办理且流程未结束时可出现 `撤回`/`催办`，断言时需结合当前用户和流程状态。
- 右下角操作身份卡片固定悬浮，出现在所有业务页快照和截图里，不属于列表内容。
- 切换 Tab 或关闭抽屉后列表异步刷新，先 `wait` 目标文本再断言或截图。
