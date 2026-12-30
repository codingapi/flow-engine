# 审批动作与流程管理操作

> 模块 `app-pc` · 范围为审批动作与流程管理操作 · 前置见[验证说明](../SKILL.md)。

审批抽屉除 `通过`/`拒绝` 外，还按节点配置提供 `保存`、`加签`、`减签`、`转办`、`退回`、`委派`、自定义按钮，以及按流程状态显示的 `撤回`、`催办`、`重新发起`、`关闭`；列表还提供 `同步流程`。

## Sub-features

- `action-pass` 点击 `通过` 弹出 `审批通过`，填写审批意见后确定，提示 `操作成功` 并关闭抽屉。
- `action-reject` 点击 `拒绝` 弹出 `审批拒绝`，填写 `拒绝意见` 后确定；流程按策略退回/结束。
- `action-save` 点击 `保存` 无弹窗，直接提交保存请求并提示 `流程数据已保存`。
- `action-return` 点击 `退回` 弹出 `退回审批`：`退回节点` Select（`请选择退回节点`）+ `审批意见`（0/500，含常用意见）。
- `action-transfer` 点击 `转办` 弹出 `转办审批`：`转办人员` Select（`请选择转办人员`）+ `审批意见`。
- `action-delegate` 点击 `委派` 弹出 `委派审批`：`委派人员` Select（`请选择委托人员`）+ `审批意见`。
- `action-add-audit` 点击 `加签` 弹出 `加签审批`：`加签人员` Select（`请选择加签人员`）。
- `action-reduce-audit` 仅在顺序/合并审核且节点还有其他待办审批人时显示 `减签`，点击弹出 `减签审批`：`减签人员` 多选（`请选择减签人员`）；单人节点、任意审核/任意一人节点和合并多条记录批量待办中不显示。
- `action-revoke` 满足条件（当前操作人的已办记录、流程未结束、非自动办结、节点启用撤回）时显示 `撤回`，Popconfirm `确认要撤销审批吗？`。
- `action-urge` 启用催办策略且流程未结束时，在满足条件（当前操作人的已办记录、非自动办结）的记录上显示 `催办`，Popconfirm `确认要催办审批用户吗？`。
- `action-reissue` 正常结束（`SATE_FLOW_FINISH`）流程且当前操作人为流程管理员时显示 `重新发起`，Popconfirm `确认要重新发起该流程吗？` 并说明复制表单数据。
- `action-close` 所有审批/详情抽屉都有 `关闭`，关闭后回到列表。
- `force-sync` 流程管理员在「全部流程」的运行中（`flowState=0`）行看到 `同步流程`，Popconfirm `确认将该流程的配置同步为最新流程设计吗？`；成功提示 `同步成功` 或 `该流程已是最新设计，无需同步`。
- `custom-button` 节点按钮配置中的自定义按钮按配置渲染：`triggerType` 映射到内建动作组件；`triggerFrontEvent` 只派发前端事件、不调用后端动作；自定义脚本返回 `PASS` 时按通过动作预检并提交。
- `action-pass-precheck` 开启合并审批时，`通过` 先预检并可能在 `审批通过` 弹窗内显示多组操作人选择、不提交记录告警和手工节点选择；签名必填时弹窗还会出现 `审批签名` 字段。

## How to get to it (user POV)

- 用 `user1/123456` 登录，进入 `待办中心` → `我的待办`，点击某行 `办理` 打开审批抽屉，动作按钮在抽屉顶部。
- 抽屉右侧可折叠 `流程记录` 侧栏，显示节点执行历史和当前节点；`审批意见` 输入框带有常用意见快捷按钮（示例 app-pc 注册的 `AdviceView`）。
- 流程管理员在「全部流程」运行中行尾可看到 `同步流程`。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-approval-actions --feature approval-actions --port 19421
```

先取消各动作弹窗，保存编辑并重新打开，确认原值保留。张三通过后在详情中无重新发起入口。管理员从同一实例的详情重新发起，核对新实例编码和复制的表单。拒绝后返回开始节点见[发起与审批](./initiate-and-approve.md)。

**action-transfer**　张三转交给 admin。张三少一条待办，admin 按实例编码打开相同的表单。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-transfer --feature action-transfer --port 19421
```

**action-delegate**　张三委派给 admin。admin 通过后，张三重新收到原实例的待办。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-delegate --feature action-delegate --port 19421
```

**action-return**　选开始节点退回，由 admin 确认同一实例回到了开始节点。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-return --feature action-return --port 19421
```

**action-audit**　顺序审核中加签 admin，先确认其尚不可见。张三减签后重新打开，减签按钮消失。再加签并由张三通过，admin 收到该实例。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-audit --feature action-audit --port 19421
```

**多人减签边界**　从设计器导入并启用对应策略，管理员发起时同时选张三和李四。任意审核应两人都收到待办，任意一人应只有一人收到。分别打开可办理记录，核对减签隐藏。一人通过后两人列表均无该实例。合并审核使用全员通过比例，移除李四后应隐藏减签，张三通过后两人均无待办。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-any --feature action-any --port 19421
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-random --feature action-random --port 19421
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-countersign --feature action-countersign --port 19421
```

**action-admin**　管理员先对最新设计同步，再到流程设计改标题并保存。仅同步选中实例，第二次同步应跳过。对已办发起催办和撤回，核实原审批人不再有待办，发起人重新收到开始节点。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-admin --feature action-admin --port 19421
```

**action-manual**　用真实导出文件准备人工分支，导入后发起。张三选择线上分支并指定李四。李四收到线上复核，线下分支没有生成待办。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-manual --feature action-manual --port 19421
```

**action-merge**　连续发起两条同策略的申请，张三只能看到一条合并待办。空选被阻止，查看第二条后返回，全选通过后已办中出现两个不同实例。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-merge --feature action-merge --port 19421
```

**action-partial**　张三全选三条合并申请，在同一个通过窗口分别给两组指定李四和管理员。张三已办应增加三条，两名接收人各自收到所属组。李四全选需要单独选择人工分支的两条记录，核对“以下流程记录本次不提交”提示和失败明细。应无审批提交请求，重新登录后仍看到原来的两条记录。混合可提交与受阻记录同窗的情形由[组件测试](../../../../.cursor/skills/verify-flow-engine/features/components.md)覆盖。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-partial --feature action-partial --port 19421
```

**action-custom**　导出示例并通过导入面板建立签名流程。前端按钮弹出 compile 且不发审批命令。后端自定义按钮经过预检，缺签名时阻止提交，填签名并点常用意见后通过。李四能从抄送打开同一实例且没有通过按钮。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-action-custom --feature action-custom --port 19421
```

### 分步定位

手工分步演示的前提如下。

- 全新实例（`--run-id proof`），`user1` 的种子待办有两条；用 `user1/123456` 登录。
- 以下手工演示只打开弹窗后 `取消`，不提交；提交通过/拒绝后会改待办，需要干净状态时换 run。

- **登录 user1 并打开种子待办审批抽屉。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "待办中心" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/approval-actions/drawer.txt --run-id proof`
- **逐个检查动作弹窗（只读，点取消）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "加签" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "加签审批" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/approval-actions/add-audit.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "转办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "转办审批" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "退回" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "退回审批" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "委派" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "委派审批" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/approval-actions/delegate.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "保存" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程数据已保存" --run-id proof`
  - 结果：加签/转办/退回/委派分别弹出各自 `*审批` 弹窗；保存无弹窗，提示 `流程数据已保存` 且抽屉保持打开。
- 管理员重新发起、同步和催办需要不同的流程状态。按本页独立场景执行，脚本会准备前置记录并切换账号。

## Gotchas

- 种子待办抽屉只有 `通过`、`拒绝`、`保存`、`加签`、`转办`、`退回`、`委派`、`关闭`；`减签` 只在顺序/合并审核且有多个当前审批人、且不是合并多条记录批量待办时显示。
- 拒绝弹窗字段标签是 `拒绝意见`，但输入框在无头快照中的可访问名仍是 `请输入审批意见`；沿用 `fill --role textbox --name "请输入审批意见"` 可填写。
- 自定义按钮带 `triggerFrontEvent` 时只派发前端事件，不发后端动作请求；不要通过等待 `操作成功` 验证该模式。
- `加签`/`减签`/`转办`/`委派` 的人员选择器默认只列出当前流程的 `createOperator`（或当前节点审批人），种子数据下可能只有一个可选人员；这是值提供策略，不是弹窗未加载。
- 转办/退回/委派弹窗的 `审批意见` 仅在节点意见必填或命中自定义策略时出现；可见时带 `0 / 500` 计数与 `常用意见` 按钮。
- `退回节点` 下拉来自后端下发的历史节点（`backNodes`），开始节点没有可退回节点，因此开始节点待办不显示 `退回` 按钮。
- `重新发起` 只在已完成流程且当前操作人为流程管理员时出现；普通用户打开同一条已完成流程详情只有 `关闭`。
- `撤回`/`催办` 只在当前操作人自己的已办记录且流程未结束时出现；待办记录、已完成流程和自动办结记录都不显示。
- `同步流程` 仅流程管理员且行 `flowState=0` 时显示；对未修改的流程确认后会提示 `该流程已是最新设计，无需同步`，这是正常分支而非失败。
- 点击审批动作会立即提交（除需要弹窗确认的动作外）；只验证弹窗时务必点 `取消`，不要在种子数据上确认。
