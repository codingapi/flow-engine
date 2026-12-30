# 流程配置：画布、节点与策略

> 模块：PC 端流程设计 · 范围：节点画布与流程设置 · 前置：[验证索引](./README.md)

设计器的「流程设计」Tab 提供节点画布、「更多参数」Tab 提供流程级策略；各类节点按其能力展示基础策略、按钮和表单字段权限。

## Sub-features

- `canvas-node-adder` 悬停画布连接线的 `.flow-canvas-adder` 出现加号按钮，点击弹出可添加节点列表：`审批节点`、`条件控制`、`延迟节点`、`办理节点`、`包容控制`、`人工控制`、`抄送节点`、`并行控制`、`路由节点`、`子流程节点`、`触发节点`。
- `canvas-tools` 画布工具栏可切换鼠标与触控板模式、横纵布局、缩放、适应画布、撤销、重做、小地图及只读。下载 PNG 和 JPEG 后核对文件头。
- `canvas-delete` 悬停普通审批节点，在右上角删除该节点，撤销后画布恢复。
- `node-view-code` 点击审批节点的 `代码`，在视图代码抽屉内切换主题与全屏，写入注释、保存并重新打开确认。
- `canvas-branch-adder` 条件/并行/包容/人工控制的节点卡片内有 `添加条件分支`（人工控制也复用该文案）/ `添加并行分支` / `添加包容分支`，点击追加分支块；分支块下方有自己的连接线加号，可往分支内添加节点。
- `node-sidebar-tabs` 点击节点打开右侧配置栏，含 `基础配置`、`按钮配置`、`权限配置` 三个 Tab（按节点类型有差异），顶部有 `复制节点 ID` 和节点 ID。
- `node-approval-strategy` 审批节点基础配置（办理节点不提供撤回配置）：`视图名称`、`视图标题`、`操作人设定方式`（脚本指定/发起人设定/审批人设定）、`当前操作人`或`设定人员范围`、`最大可选人数`、`待办标题`、`多人审批策略`（循序提交/合并审核/任意审核/任意一人）、`会签通过比例`、`相同人员提交配置`（自动通过/手动审批）、`异常配置`、`重新提交配置`（跳转到撤回节点/从头逐级提交）、`审批意见是否必填`、`审批签名是否必填`、`隐藏审批意见`、`超时类型`（自动提醒/自动同意/自动拒绝）、`超时时间(分钟)`、`启用合并审批`、`合并类型`（审批人合并/发起人合并/提交人合并）、`启动撤回功能`、`撤回方式`（撤回到当前节点/撤回上级节点）。
- `node-other-strategy` 其他节点策略：条件分支 `优先级`/`条件表达式`；路由节点 `路由表达式`；延迟节点 `延迟时间类型`（秒/分/时/天）/`延迟时间`；触发节点 `触发表达式`；子流程节点 `子流程表达式`/`结果判定脚本`/`创建后并提交`/`展示主流程记录`/`允许重置子流程`/`异常配置`；抄送节点与办理节点复用操作人/待办标题/异常配置。
- `node-script-modal` 脚本字段（条件表达式、路由表达式、触发表达式、子流程表达式、操作人范围等）的 `编辑` 打开对应弹窗（`条件配置`/`路由配置`/`触发配置`/`子流程配置`/`标题配置`/`异常配置`/`操作人配置`）；`高级配置` 进入 CodeMirror，支持工具栏 `编译验证`。
- `node-buttons` 审批/办理节点 `按钮配置` 表格列 ID/标题/类型/启用/操作；内建动作行按启用状态提供 `编辑`/`↑`/`↓`，`删除` 只对自定义按钮显示；审批节点默认动作含通过/拒绝/保存/加签/减签/转办/退回/委派；`自定义按钮` 打开 `编辑按钮` 弹窗。
- `node-custom-button` `编辑按钮` 弹窗包含 `按钮名称`、`按钮图标`、`按钮样式`、`显示条件`、`脚本类型`（前端模式/后端模式）、`前端触发事件`或`后端执行脚本`、`触发动作`。
- `node-permissions` `权限配置` 按 `表单：<表单名称>` 与子表单分别列出字段，列为 名称/编码/可编辑/只读/隐藏；每个字段是一个单选状态，打开一个开关会关闭另外两个，关闭当前开关不会改变状态；保存后后端可能自动补写默认 WRITE 权限。
- `workflow-more-params` `更多参数` Tab 包含 `干预配置`（开启）、`催办策略`（开启）、`催办间隔时间`（单位秒）、`循环防护配置` / `最大嵌套深度`。

## How to get to it (user POV)

- 在流程设计列表点击已保存流程的 `编辑`，切到 `流程设计` Tab。
- 悬停连接线中点出现蓝色加号，点击选择节点类型；点击节点打开右侧配置栏。
- 分支配置需要先选中分支块节点（如 `条件分支节点`），再在右侧栏点 `编辑`。
- 画布内容超出视口时，鼠标滚轮上下平移画布；`更多参数` 在整个设计面板的顶层 Tab。

## Driving it with control-flow-engine

### 全程复跑

在仓库根目录按 [SKILL.md](../SKILL.md) 准备 `scripts/server.jar`、Chrome 与 `playwright-core`。下列命令自动启动独立实例，执行健康检查及全部设计器页面，再清理本次实例。各页共用一次运行，重复执行需更换 `--run-id`。

```bash
.claude/skills/verify-flow-engine/scripts/designer.mjs --run-id pc-designer-final --port 19461
```

切换输入模式和布局，缩放、适配、只读、查看小地图，添加、撤销、重做、删除、恢复审批节点，校验下载的 PNG 和 JPEG 文件签名。编辑节点视图代码后保存再打开，开关内置动作，增删和排序自定义动作，检查字段权限互斥与更多参数回读。各种节点的配置和执行见[分支及特殊节点](./complex-routing-flows.md)。

检查 `artifacts/verify-flow-engine/pc-designer-final/summary.json` 的 `status=passed`、`cleaned=true`。本页在同级 `workflow-design-canvas/` 目录留存动作前后截图和无障碍快照，重点核对 `横向布局`、`只读与小地图`、`删除审批节点`、`diagram.png`、`diagram.jpeg`、`重开节点视图代码`、`持久化分支图`。

### 逐步操作

以下命令用于单步观察，使用单独启动并通过健康检查的 `proof` 实例。

**操作前提**

- 已完成 [`workflow-design-form.md`](./workflow-design-form.md) 的步骤并保存 `verify-config`，当前已关闭设计面板。
- 新保存的流程默认是 `启用`；只有列表显示 `禁用` 时才需要点击状态链接启用。

- **打开 verify-config 的设计面板与流程设计 Tab。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "编辑" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "开始节点" --run-id proof`
- **在开始与结束之间添加审批节点并设为发起人设定。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser hover --selector ".flow-canvas-adder" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --selector ".flow-canvas-adder .anticon-plus-circle" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "审批节点" --within ".ant-popover:not(.ant-popover-hidden)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --selector ".gedit-flow-activity-node" --index 2 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "基础配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "操作人设定方式" --value "发起人设定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-canvas/approval-strategy.png --run-id proof`
  - 结果：侧栏出现 `设定人员范围` 与 `最大可选人数`，`操作人设定方式` 显示 `发起人设定`。
- **查看按钮配置与自定义按钮弹窗。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "按钮配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "自定义按钮" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-canvas/buttons.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "自定义按钮" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "编辑按钮" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "编辑按钮" --absent --run-id proof`
- **查看权限配置。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "权限配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "表单：验证表单" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-canvas/permissions.txt --run-id proof`
  - 结果：表格含 `金额`/`amount`，列有 `可编辑`、`只读`、`隐藏` 三个 Switch；示例：切到 `只读` 后状态为 `[false,true,false]`，再切到 `隐藏` 后为 `[false,false,true]`。
- **查看更多参数。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "更多参数" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "循环防护配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-canvas/more-params.txt --run-id proof`
  - 结果：出现 `干预配置`/`催办策略` 两个 `开启` Switch、`催办间隔时间`（默认 60）与 `最大嵌套深度`（默认 10）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "催办间隔时间" --value "30" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "最大嵌套深度" --value "5" --run-id proof`
- **添加条件控制并配置条件分支脚本。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser hover --selector ".flow-canvas-adder" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --selector ".flow-canvas-adder .anticon-plus-circle" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件控制" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "条件控制" --within ".ant-popover:not(.ant-popover-hidden)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "条件分支节点" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件表达式" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click-in --label "条件表达式" --text "编辑" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "高级配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --selector ".ant-modal .cm-content" --value $'// @CUSTOM_SCRIPT\n// @SCRIPT_TITLE 条件\n// @SCRIPT_META {"variables":[],"groups":[],"relations":[]}\ndef run(request){\n    return request.getFormData(\'amount\') == \'yes\'\n}' --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "编译验证" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "脚本编译成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确认" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件配置" --absent --run-id proof`
  - 结果：`条件表达式` 预览变为条件脚本标题 `条件`。
- **把第二个条件分支设为 false，保留真正的兜底路径。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "条件分支节点" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件表达式" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click-in --label "条件表达式" --text "编辑" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "高级配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --selector ".ant-modal .cm-content" --value $'// @CUSTOM_SCRIPT\n// @SCRIPT_TITLE 兜底前跳过\n// @SCRIPT_META {"variables":[],"groups":[],"relations":[]}\ndef run(request){\n    return false\n}' --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "编译验证" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "脚本编译成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确认" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "条件配置" --absent --run-id proof`
- **在第一个条件分支内添加审批节点并保存。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wheel --delta-y 300 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "[...document.querySelectorAll('.flow-canvas-adder')].map((e,i)=>i+':'+(e.dataset.from||'')+'->'+(e.dataset.to||'')+' @'+Math.round(e.getBoundingClientRect().left)).join(' ## ')" --run-id proof`
  - 仅匹配分支连接线。根据 `data-from` 和分支优先级核对目标，完整脚本使用具体的节点 ID 定位。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser hover --selector '.flow-canvas-adder[data-from^="$blockOrderIcon$"]' --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --selector ".flow-canvas-adder .anticon-plus-circle" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "审批节点" --within ".ant-popover:not(.ant-popover-hidden)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "document.querySelectorAll('.gedit-flow-activity-node').length >= 8" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "[...document.querySelectorAll('.gedit-flow-activity-node')].map(e=>e.innerText.trim().split('\\n')[0]).join(',')" --run-id proof`
  - 结果：节点列表包含第二个 `审批节点`（位于第一个条件分支内）以及 `条件分支节点`、`其他情况`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "保存" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程已经保存." --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-canvas/condition-flow.png --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --absent --run-id proof`

## Gotchas

- 画布连接线只有在悬停后才渲染加号 `.anticon-plus-circle`；使用 `browser hover --selector ".flow-canvas-adder" --index N`，再点击加号。
- `browser hover` 使用 DOM mouseover 事件触发 React 悬停态；不要在悬停前对画布元素调用 `scrollIntoView` 或大范围滚轮，否则加号可能立即隐藏。
- 添加节点弹层里的节点名称与画布已有节点同名；必须用 `--within ".ant-popover:not(.ant-popover-hidden)"` 限定点击目标。
- 分支内添加节点的连接线在条件节点下方，默认可能不在视口内；可点击适应画布按钮或滚轮平移。先将节点 `data-node-id` 与连接线 `data-from` 对齐，再操作目标加号。
- 添加节点弹层异步渲染；点击连接线加号后先 `browser wait --text "<节点名>"` 再 `click --within`，否则 `no visible element`。
- 删除画布节点：先 `browser hover --selector '.gedit-flow-activity-node > div > div > div[style*="padding: 3px"]' --index N` 让节点右上角 `close-circle` 变为可见，再 `browser click --selector '.gedit-flow-activity-node .anticon-close-circle' --index 0`；直接点击节点卡片可能不打开侧栏，可改用节点内唯一文本（如 `流程创建者`）。
- 节点卡片中心可能落在 `添加条件分支` 等按钮上；打开侧栏请点击节点标题文本（`--text "条件分支节点" --index 0`）或节点卡片内标题 span。
- 点击画布 `审批节点` 的标题文字可能同时命中其它同名节点；用 `--index 0` 选中流程中的第一个，或先在画布上滚动确认。
- 条件脚本必须保留 `// @CUSTOM_SCRIPT`；否则弹窗切回可视化条件构建器。脚本编辑器是 CodeMirror，必须用 `fill --selector ".ant-modal .cm-content"`。
- `更多参数` 有两个同名 `开启` Switch（干预配置、催办策略），用 `browser field --label "开启" --index 0/1` 区分。
- `权限配置` 每个字段的三个 Switch 是互斥单选（打开一个会关闭另外两个）；修改前先确认字段行，避免把种子字段改成只读/隐藏。
- `按钮配置` 中内建动作行没有 `删除`（仅自定义按钮有），不要用固定删除链接数断言按钮数量。
- 保存前 `版本另存` 不会包含未保存的画布改动（见 [`workflow-versions-io.md`](./workflow-versions-io.md)）。
