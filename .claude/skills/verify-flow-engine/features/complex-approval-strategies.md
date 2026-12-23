# 复杂流程：审批节点策略与字段权限

审批/办理节点的策略决定操作人来源、多人审批方式、超时行为、撤回/重新提交、意见校验和待办合并；权限配置决定表单字段在各节点的可编辑/只读/隐藏状态。

## Sub-features

- `operator-load-script` `操作人设定方式=脚本指定`：显示 `当前操作人` 脚本预览 + `编辑`（弹窗 `操作人配置`），脚本返回操作人键列表，默认 `[request.getCreatedOperatorKey()]`（流程创建者）。
- `operator-load-initiator` `操作人设定方式=发起人设定`：显示 `设定人员范围` 脚本 + `最大可选人数`（默认 -1 不限制）；发起流程点 `通过` 时弹出 `请选择操作人`。
- `operator-load-approver` `操作人设定方式=审批人设定`：显示 `设定人员范围` + `最大可选人数`；由上一审批人在审批时选择下一节点操作人。
- `operator-max-count` `最大可选人数` 控制发起人/审批人可选人数：1 为单选，>1 限制多选数量，-1 不限制。
- `multi-operator-strategy` `多人审批策略` 可选 `循序提交`（默认）、`合并审核`、`任意审核`、`任意一人`。
- `multi-operator-ratio` 选择 `合并审核` 后显示 `会签通过比例`，按比例判定是否通过。
- `same-operator` `相同人员提交配置` 可选 `自动通过`（提交人与审批人相同自动通过）或 `手动审批`。
- `resubmit-strategy` `重新提交配置` 可选 `跳转到撤回节点` 或 `从头逐级提交`。
- `advice-policy` `审批意见是否必填`、`审批签名是否必填`、`隐藏审批意见` 三个 Switch 控制动作弹窗的意见展示与必填校验。
- `timeout-strategy` `超时类型` 可选 `自动提醒`/`自动同意`/`自动拒绝`，`超时时间(分钟)` 输入整数（界面默认显示 86400000）。
- `record-merge` `启用合并审批` 开启后显示 `合并类型`：`审批人合并`（同一当前审批人）、`发起人合并`、`提交人合并`；合并后的待办需要先选择记录再批量提交（不支持批量的动作如减签在合并多条时隐藏）。
- `revoke-strategy` `启动撤回功能` 开启后显示 `撤回方式`：`撤回到当前节点`（下级全部作废）或 `撤回上级节点`（下级已审批则不能撤回）。
- `error-trigger` `异常配置` 脚本在节点未匹配到任何操作人时触发，默认提示「流程未匹配到审批人，无法继续处理，请联系流程管理员」；弹窗标题 `异常配置`。
- `field-permission` `权限配置` 对每个字段独立设置 `可编辑/只读/隐藏`，作用于该节点的表单视图。
- `urge-strategy` `更多参数` 的 `催办策略` 开启后流程显示 `催办` 入口；`催办间隔时间` 控制频繁催办间隔。

## How to get to it (user POV)

- 打开某流程设计面板 → `流程设计` Tab → 点击审批/办理/抄送节点打开右侧栏 → `基础配置`、`按钮配置`、`权限配置`。
- 策略项都是即时保存在设计器内存中；关闭设计面板不保存，需点 `保存` 才持久化。
- 发起人设定在发起抽屉的 `请选择操作人` 弹窗中生效。

## Driving it with control-flow-engine

Preconditions:

- 已完成 [`workflow-design-form.md`](./workflow-design-form.md) 创建 `verify-config`，并至少保存过一个审批节点；当前从流程列表进入 `verify-config` 设计面板的 `流程设计` Tab。
- 下面的策略选择步骤可逐项执行；修改后无需保存即可观察同屏字段显隐变化，验证持久化时点 `保存`。

- **打开审批节点并切换操作人设定方式。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --selector ".gedit-flow-activity-node" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "基础配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "操作人设定方式" --value "发起人设定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/approval-strategies/initiator-select.txt --run-id proof`
  - 结果：出现 `设定人员范围` 与 `最大可选人数`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "最大可选人数" --value "2" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "操作人设定方式" --value "审批人设定" --run-id proof`
  - 结果：仍显示 `设定人员范围`/`最大可选人数`，生效节点由发起改为上一审批人。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "操作人设定方式" --value "脚本指定" --run-id proof`
  - 结果：字段变回 `当前操作人`，预览 `流程创建者`。
- **切换多人审批策略并观察会签比例。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "多人审批策略" --value "合并审核" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "会签通过比例" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "会签通过比例" --value "60" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "多人审批策略" --value "任意审核" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "多人审批策略" --value "任意一人" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "多人审批策略" --value "循序提交" --run-id proof`
- **配置相同人员、重新提交、超时、合并与撤回策略。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "相同人员提交配置" --value "手动审批" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "重新提交配置" --value "从头逐级提交" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "超时类型" --value "自动拒绝" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "超时时间(分钟)" --value "30" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "启用合并审批" --value on --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "合并类型" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "合并类型" --value "发起人合并" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "启动撤回功能" --value on --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "撤回方式" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "撤回方式" --value "撤回上级节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/approval-strategies/strategies-configured.png --run-id proof`
- **检查意见策略与异常配置弹窗。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "审批意见是否必填" --value on --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "隐藏审批意见" --value off --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click-in --label "异常配置" --text "编辑" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "异常配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/approval-strategies/error-trigger.txt --run-id proof`
  - 结果：弹窗内含 `异常处理`、`异常提示`、`提示信息`、`高级配置`、`重置脚本`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "异常处理" --absent --run-id proof`
- **在权限配置中切换字段权限。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "权限配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "表单：验证表单" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "JSON.stringify([...document.querySelectorAll('.ant-table-tbody tr')].map(r=>r.innerText.replace(/\\s+/g,' ').slice(0,80)))" --run-id proof`
  - 结果：字段行 `金额` 右侧三个 `role=switch`，当前 `可编辑=true`、`只读=false`、`隐藏=false`。
- **执行验证（审批意见必填）。**
  - 保存并启用流程后，用 `user1` 发起并点 `通过`；若节点开启 `审批意见是否必填`，不填意见直接点弹窗 `确定` 会被表单校验拦截，填入意见后才能提交。

## Gotchas

- 右侧栏很多开关是 AntD Switch，`browser field --value on/off` 可用；`操作人设定方式`、`多人审批策略` 等下拉选项必须传中文文本，不能用枚举值（如 `INITIATOR_SELECT`）。
- `超时时间(分钟)` 默认显示 `86400000` 是设计器里的原始存储值（毫秒/分钟口径可能随版本），不要把它当分钟数直接断言；验证时改为 `30` 之类的小整数再观察保存结果。
- 切换 `多人审批策略` 为 `合并审核` 才会渲染 `会签通过比例`；切到其它选项后该字段消失。切回 `循序提交` 时保留或清空比例字段的行为需以页面为准。
- `启用合并审批` 开启后才显示 `合并类型`（默认 `审批人合并`）；合并后的待办页面会在多条记录时要求勾选要处理的流程，`减签` 等不可批量动作会隐藏。
- `启动撤回功能` 与 `撤回方式`（默认 `撤回到当前节点`）在默认新建的审批节点上就是展开的，`启动撤回功能` 默认开启。
- `异常配置` 弹窗标题与侧栏字段名同名，弹窗内实际文案是 `异常处理`；关闭弹窗后应等待 `异常处理` 消失，不能用 `wait --text "异常配置" --absent`。
- 右侧栏较长，靠下的 Switch（如 `审批意见是否必填`）在视口外时依赖 `browser field` 滚动并等待位置稳定后再点击；助手已包含该等待，若脚本自己点击需先滚动。
- 权限配置的三个 Switch 独立开关，不能假设切换一个会互斥另一个；若同时打开可编辑和只读，以保存后的后端结果为准。
- 以上策略切换若未保存就关闭面板会被丢弃；需要执行流程验证时先保存，再按 [`complex-routing-flows.md`](./complex-routing-flows.md) 的启用与发起步骤操作。