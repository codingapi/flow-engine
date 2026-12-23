# 复杂流程：分支、路由与特殊节点

设计器提供条件、并行、包容、人工四种分支容器，以及路由、延迟、抄送、办理、触发和子流程节点；条件分支按脚本结果选择路径，是复杂流程验证的基础路径。

## Sub-features

- `condition-config` 条件控制默认生成 2 个条件分支 + 1 个 `其他情况`（else）分支；每个条件分支侧栏含 `优先级` 与 `条件表达式`，点击 `编辑` 打开 `条件配置` 弹窗（可视化条件构建器 + `高级配置` 脚本模式）。
- `condition-script-return` 条件脚本 `def run(request){ return <布尔表达式> }` 决定是否命中该分支；`编译验证` 成功提示 `脚本编译成功`。
- `condition-else-fallback` 所有条件分支都不命中时走 `其他情况` 分支；`其他情况` 分支没有条件脚本。
- `condition-branch-child` 分支容器节点下方有独立连接线加号，可在分支内部添加其他节点（如审批节点），分支内节点只在该分支被选中时执行。
- `condition-add-branch` 条件节点卡片内 `添加条件分支` 可新增分支；优先级按顺序排列。
- `parallel-config` `并行控制` 默认 2 个并行分支，`添加并行分支` 追加；并行分支全部执行后再汇聚。
- `inclusive-config` `包容控制` 默认 2 个包容分支 + else，`添加包容分支` 追加；每个包容分支有 `条件表达式`，命中多个分支时并行执行命中的分支。
- `manual-config` `人工控制` 默认 2 个分支，`添加包容分支` 追加；分支标题可编辑（铅笔图标，输入框 `请输入标题名称`），运行时由审批意见中的人工选择（manualNode）决定走向。
- `router-config` `路由节点` 侧栏 `路由表达式`，默认脚本返回开始节点（`request.getStartNode().getId()`）；`编辑` 打开 `路由配置` 弹窗，脚本返回目标节点 ID。
- `delay-config` `延迟节点` 侧栏 `延迟时间类型`（秒/分/时/天）与 `延迟时间`，默认 5 秒；保存后到期自动流转。
- `notify-config` `抄送节点` 复用操作人加载、待办标题和异常配置；审批后生成抄送记录，可在「我的抄送」查看。
- `handle-config` `办理节点` 与审批节点策略大体一致，按钮配置侧重自定义按钮（`自定义按钮`）。
- `trigger-config` `触发节点` 侧栏 `触发表达式`，默认脚本打印 `hello trigger node.`；`编辑` 打开 `触发配置` 弹窗。
- `subprocess-config` `子流程节点` 侧栏包含 `子流程表达式`、`结果判定脚本`、`创建后并提交`、`展示主流程记录`、`允许重置子流程` 与 `异常配置`；默认脚本 `request.toCreateRequest()` 创建子流程，结果脚本等待全部子流程结束。
- `subprocess-reset` 开启 `允许重置子流程` 且子流程汇聚完成后，主流程下游待办的详情会携带 `resetSubProcess` 能力（前端提供 reset API 能力，按钮呈现需按版本确认）。
- `condition-execution` 已保存并启用的条件流程按表单字段值走不同分支：命中分支会生成分支内节点待办，未命中则直接进入 else 路径结束。

## How to get to it (user POV)

- 设计器 `流程设计` Tab 画布：悬停连接线加号 → 选择节点类型；分支容器节点内自带 `添加条件分支` 等链接。
- 节点配置在右侧栏 `基础配置`；脚本字段点击 `编辑` 打开脚本弹窗。
- 发起/审批流程在 `待办中心`，流程记录显示实际经过的节点。

## Driving it with control-flow-engine

Preconditions:

- 已完成 [`workflow-design-form.md`](./workflow-design-form.md)、[`workflow-design-canvas.md`](./workflow-design-canvas.md)，`verify-config` 已保存（含一个发起人设定审批节点、一个条件控制、第一个条件分支脚本 `amount == 'yes'`、分支内一个审批节点），当前设计面板已关闭。
- 需要干净数据库时使用新的 `run-id` 重新执行前置步骤。

- **确认 verify-config 已启用。**
  - 新建的 `verify-config` 保存后默认为 `启用`，无需再点启用；先用 snapshot 或列表文本确认状态为 `启用`。
  - 若列表显示 `禁用`（例如从旧文件导入），再执行 `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "禁用" --index 0 --run-id proof`，等待 `确认要启用吗？` 后点击 `确定`。
- **切换到 user1 并发起满足条件的流程（金额 = yes）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "localStorage.clear()" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "待办中心" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser reload --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "你有一条待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "验证配置流程" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "金额" --value "yes" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择操作人" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 3" --run-id proof`
- **审批第一节点，观察分支内待办生成。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/complex-routing/branch-next-node.txt --run-id proof`
  - 结果：流程记录里当前审批节点之后出现分支审批节点（未执行，待审批人 张三）。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "同意-条件分支" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 3" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/complex-routing/after-branch-created.png --run-id proof`
  - 结果：待办数量仍为 3（关闭 1 条、新建分支内 1 条），最新待办是该实例的分支审批节点。
- **审批分支节点并确认流程完成。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "分支节点通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 2" --run-id proof`
  - 结果：分支内节点通过后流程结束，待办回到种子两条。
- **发起不满足条件流程（金额 = no），确认不进入分支。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择发起流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "验证配置流程" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "金额" --value "no" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "请选择操作人" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批详情" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 3" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "办理" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程记录" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "审批通过" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "请输入审批意见" --value "不满足条件" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "操作成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "window.__flowVerify.findMatches('link','办理',false).length === 2" --run-id proof`
  - 结果：不满足条件时审批第一节点后没有生成分支待办，流程直接结束。
- **其他分支/节点类型的配置入口（只读检查，不保存）。**
  - 编辑 `verify-config` → `流程设计` Tab；在画布上分别通过连接线加号添加 `并行控制`、`包容控制`、`人工控制`、`路由节点`、`延迟节点`、`抄送节点`、`办理节点`、`触发节点`、`子流程节点`。
  - 点击各节点标题，按 [`workflow-design-canvas.md`](./workflow-design-canvas.md) 的标签表检查右侧栏字段并截图到 `artifacts/verify-flow-engine/proof/complex-routing/`。
  - `路由节点`、`触发节点`、`子流程节点` 的脚本 `编辑` 分别打开 `路由配置`、`触发配置`、`子流程配置`；`检查节点` 不保存即可关闭设计面板丢弃改动。

## Gotchas

- 条件分支默认有 2 个分支和一个 else；`条件分支节点` 的 `默认条件（允许执行）` 也是 true，会命中第一个分支，要验证 else 路径需把两个条件分支脚本都改为 false。
- 条件脚本的 `// @CUSTOM_SCRIPT` 标记和 CodeMirror `fill --selector ".ant-modal .cm-content"` 规则与画布一节相同；`return true` 才是命中。
- 分支内节点连接线在画布视口外时不在 DOM 中，需要先用 `browser wheel --delta-y 300` 平移；之后 `.flow-canvas-adder` 的 index 顺序按 DOM 排列（index 0 主链路，index 1/2/3 对应优先级 1、优先级 2、其他情况），添加新分支/节点后会变化，操作前先用 `eval` 列出 `data-from`/`data-to` 与横坐标。
- 审批弹层异步渲染；点击 `通过` 后先 `wait --text "审批通过"` 再填充 `请输入审批意见`，否则会报 `no visible element`（审批意见非必填时点击 `确定` 仍可提交，但会丢失意见）。
- `并行控制`、`包容控制`、`人工控制` 的分支条件/标题编辑方式与条件分支类似，但当前验证路径只覆盖到条件分支的完整执行；其他分支配置完成后必须在新的干净实例或重置后的流程中发起来验证节点生成，不要在同一 run 中混用旧待办计数。
- `路由节点` 脚本返回的是节点 ID（默认返回开始节点 ID），不是节点名称；目标节点必须存在于当前流程中。
- `延迟节点` 默认 5 秒；轮询等待时不要用固定 `sleep` 当作流转完成证明，应等待下游待办或流程记录变化。
- `特殊节点` 中 `抄送节点` 需要配置操作人脚本，默认返回流程创建者；抄送记录在 `我的抄送` 查看，种子数据下该 Tab 为空是正常的。
- `子流程节点` 的默认脚本 `request.toCreateRequest()` 会创建当前流程类型的新实例，可能递归；验证子流程应配置为另一个已启用的目标流程，并注意 `最大嵌套深度`（默认 10）。
- `允许重置子流程` 的 UI 入口在不同版本可能只暴露 presenter/API 能力而没有独立按钮；未看到按钮时如实记录，不要用 `eval` 直接调用接口冒充用户路径。