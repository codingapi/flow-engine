# 审批动作与流程管理操作

审批抽屉除 `通过`/`拒绝` 外，还按节点配置提供 `保存`、`加签`、`减签`、`转办`、`退回`、`委派`、自定义按钮，以及按流程状态显示的 `撤回`、`催办`、`重新发起`、`关闭`；列表还提供 `同步流程`。

## Sub-features

- `action-pass` 点击 `通过` 弹出 `审批通过`，填写审批意见后确定，提示 `操作成功` 并关闭抽屉。
- `action-reject` 点击 `拒绝` 弹出 `审批拒绝`，填写审批意见后确定；流程按策略退回/结束。
- `action-save` 点击 `保存` 无弹窗，直接提交保存请求并提示 `流程数据已保存`。
- `action-return` 点击 `退回` 弹出 `退回审批`：`退回节点` Select（`请选择退回节点`）+ `审批意见`（0/500，含常用意见）。
- `action-transfer` 点击 `转办` 弹出 `转办审批`：`转办人员` Select（`请选择转办人员`）+ `审批意见`。
- `action-delegate` 点击 `委派` 弹出 `委派审批`：`委派人员` Select（`请选择委托人员`）+ `审批意见`。
- `action-add-audit` 点击 `加签` 弹出 `加签审批`：`加签人员` Select（`请选择加签人员`）。
- `action-reduce-audit` 多人节点点击 `减签` 弹出 `减签审批`：`减签人员` 多选（`请选择减签人员`）；单人节点不显示。
- `action-revoke` 满足条件（当前操作人的已办记录、流程未结束、节点启用撤回）时显示 `撤回`，Popconfirm `确认要撤销审批吗？`。
- `action-urge` 启用催办策略且流程未结束时显示 `催办`，Popconfirm `确认要催办审批用户吗？`。
- `action-reissue` 已完成流程且当前操作人为流程管理员时显示 `重新发起`，Popconfirm `确认要重新发起该流程吗？` 并说明复制表单数据。
- `action-close` 所有审批/详情抽屉都有 `关闭`，关闭后回到列表。
- `force-sync` 流程管理员在「全部流程」的运行中（`flowState=0`）行看到 `同步流程`，Popconfirm `确认将该流程的配置同步为最新流程设计吗？`；成功提示 `同步成功` 或 `该流程已是最新设计，无需同步`。
- `custom-button` 节点按钮配置中的自定义按钮按 `ActionFactory` 渲染在动作行中（类型由配置的脚本/触发事件决定）。

## How to get to it (user POV)

- 用 `user1/123456` 登录，进入 `待办中心` → `我的待办`，点击某行 `办理` 打开审批抽屉，动作按钮在抽屉顶部。
- 抽屉下方 `流程记录` 显示节点执行历史和当前节点；`审批意见` 输入框带有常用意见快捷按钮。
- 流程管理员在「全部流程」行尾可看到 `同步流程`。

## Driving it with control-flow-engine

Preconditions:

- 全新实例（`--run-id proof`），`user1` 的种子待办有两条；用 `user1/123456` 登录。
- 以下动作只打开弹窗后 `取消`，不提交；提交通过/拒绝后会改待办，需要干净状态时换 run。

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
- **管理员查看已完成流程的重新发起。**
  - 用 `admin/admin` 登录，进入 `待办中心` → `全部流程`，打开一条已完成流程的 `详情`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "全部流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role link --name "详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "详情" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "重新发起" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "重新发起" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认要重新发起该流程吗？" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/approval-actions/reissue.png --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
- **管理员查看强制同步。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "同步流程" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认将该流程的配置同步为最新流程设计吗？" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "无需同步" --run-id proof`
  - 结果：出现同步确认框；对未修改的种子流程确认后提示 `该流程已是最新设计，无需同步`。

## Gotchas

- 种子待办抽屉只有 `通过`、`拒绝`、`保存`、`加签`、`转办`、`退回`、`委派`、`关闭`；`减签` 只在节点有多个当前审批人时显示，单审批人节点不渲染。
- `加签`/`减签`/`转办`/`委派` 的人员选择器默认只列出当前流程的 `createOperator`（或当前节点审批人），种子数据下可能只有一个可选人员；这是值提供策略，不是弹窗未加载。
- 转办/退回/委派弹窗的 `审批意见` 仅在节点意见必填或命中自定义策略时出现；可见时带 `0 / 500` 计数与 `常用意见` 按钮。
- `退回节点` 下拉来自后端下发的历史节点（`backNodes`），开始节点没有可退回节点，因此开始节点待办不显示 `退回` 按钮。
- `重新发起` 只在已完成流程且当前操作人为流程管理员时出现；普通用户打开同一条已完成流程详情只有 `关闭`。
- `撤回`/`催办` 只在当前操作人自己的已办记录且流程未结束时出现；待办记录、已完成流程和自动办结记录都不显示。
- `同步流程` 仅流程管理员且行 `flowState=0` 时显示；对未修改的流程确认后会提示 `该流程已是最新设计，无需同步`，这是正常分支而非失败。
- 点击审批动作会立即提交（除需要弹窗确认的动作外）；只验证弹窗时务必点 `取消`，不要在种子数据上确认。