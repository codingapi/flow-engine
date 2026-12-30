# 用户管理

> 模块 `app-pc` · 范围为用户管理 · 前置见[验证说明](../SKILL.md)。

用户管理页列出系统账号，支持创建、编辑、删除用户，并可设置流程管理员与流程委托人；内置 admin 行不显示删除入口。

## Sub-features

- `user-list` 列表展示编号、姓名、账户、角色、流程委托人、操作；种子账号为 admin（流程管理员）、张三 user1、李四 user2（普通用户）。
- `user-create-open` 点击 `创建用户` 打开「编辑用户」弹窗，包含名称、登陆账号、登陆密码、流程管理员开关、流程委托人。
- `user-create-save` 填写必填项并确认后新用户出现在列表，提示 `用户已保存`。
- `user-edit-open` 行内 `编辑` 打开同一个「编辑用户」弹窗并回填该用户信息，密码框为空。
- `user-delete` 非 admin 行 `删除` 弹出 `确认要删除该用户吗？`，确认后用户从列表消失；admin 行没有删除入口。
- `user-role-switch` 编辑/创建弹窗中的 `流程管理员` 是一个 switch 控件。

## How to get to it (user POV)

- 首页点击 `用户管理`，或直接打开 `http://127.0.0.1:19090/#/user`（需先登录）。
- 工具栏按钮 `创建用户`；每行操作列 `编辑`、`删除`（admin 行只有 `编辑`）。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-user-management --feature user-management --port 19421
```

从空表单的必填提示开始，新增普通用户，取消一次编辑，再更名、开启流程管理员、填写流程委托人。刷新后核对角色和委托人，再删除并刷新确认。检查 admin 行始终没有删除链接。

### 分步定位

手工分步演示的前提如下。

- 全新实例，`doctor --run-id proof` 通过；使用 `admin/admin` 登录。
- 以下创建后会删除测试账号，结束时列表恢复为 3 个种子账号。

- **登录并打开用户管理。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "用户管理" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "创建用户" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "张三" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/user-management/list.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/user-management/list.png --run-id proof`
  - 结果：列表有 3 行：`1 admin admin 流程管理员 无`（只有 `编辑`）、`2 张三 user1 普通用户 无`、`3 李四 user2 普通用户 无`（均有 `编辑`/`删除`）。
- **在基准状态复核操作入口数量（这一步是 baseline 断言，随后创建用户后不再成立）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "JSON.stringify({edit: window.__flowVerify.findMatches('link','编辑',false).length, del: window.__flowVerify.findMatches('link','删除',false).length})" --run-id proof`
  - 结果：输出 `{"edit":3,"del":2}`（admin 行没有删除）。
- **创建用户。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "创建用户" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "编辑用户" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：弹窗 `编辑用户`，包含 `textbox "名称"`、`textbox "登陆账号"`、`textbox "登陆密码"`、`switch "流程管理员"`、`textbox "流程委托人"`、`取消`/`确定` 按钮。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "名称" --value "验证用户" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "登陆账号" --value "verify01" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "登陆密码" --value "123456" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "用户已保存" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "verify01" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/user-management/created.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/user-management/created.png --run-id proof`
  - 结果：列表新增 `4 验证用户 verify01 普通用户 无`，带 `编辑`/`删除`。
- **打开编辑弹窗（不保存）。** 新建用户在第 4 行，编辑链接索引为 3。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "编辑" --index 3 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "编辑用户" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：`textbox "名称" = "验证用户"`、`textbox "登陆账号" = "verify01"`、`textbox "登陆密码"` 为空。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role dialog --name "编辑用户" --absent --run-id proof`
- **删除测试用户。** 删除链接只出现在 user1、user2、验证用户三行，验证用户索引为 2。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "删除" --index 2 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认要删除该用户吗？" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：出现确认气泡与 `取消`/`确定`，用户仍在列表。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "用户已删除" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "verify01" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/user-management/after-delete.txt --run-id proof`
  - 结果：`验证用户` / `verify01` 从列表消失，只剩 admin、张三、李四三行。

## Gotchas

- 创建和编辑共用同一个弹窗，标题都是 `编辑用户`，不是 `创建用户`；用弹窗内输入框和标题区分状态。
- admin 行只有 `编辑`，没有 `删除`；`删除` 链接索引从 user1 开始计数。这是前端隐藏删除入口，不是后端拒绝：用户删除接口本身未校验 admin 账号，不要绕过 UI 调用接口做证明。
- 张三 / 李四账号和种子流程由 `IdentityDemoInitializer` 在全新实例启动时创建（受 `flow.example.identity-demo-enabled` 控制，默认开启）；复用已有数据目录或关闭 demo 初始化时，种子 3 行和后续特性前置条件不成立，需要换新的 `run-id`。
- `/user` 页面没有前端角色路由守卫，普通用户也能打开；验证用户管理时仍按前置条件使用 `admin/admin`。
- 删除需要二次确认：点击 `删除` 只弹出 `确认要删除该用户吗？`，还必须点击 `确定`。
- 编辑已有用户时密码框被清空且校验必填，保存编辑需要重新输入登陆密码，否则无法提交。
- `流程管理员` 是 switch 控件，快照只显示角色名，不显示开关是否勾选；需要判断状态时用页面上下文查询 `aria-checked` 或 `.ant-switch-checked`。
- 账户 `account` 在数据库唯一；重复创建相同账号会被后端拒绝，具体错误提示以页面为准。
- 列表的 `编辑`/`删除` 每行一组，`--role link --name "编辑"` 会匹配多行，必须用 `--index` 或先看快照确认行序。
- 分页控件与右下角身份卡片同样会出现在快照中，不要当成业务元素。
