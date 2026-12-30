# 复杂流程：分支、路由与特殊节点

> 模块：PC 端流程设计 · 范围：分支及特殊节点执行 · 前置：[验证索引](./README.md)

设计器提供条件、并行、包容、人工四种分支容器，以及路由、延迟、抄送、办理、触发和子流程节点；条件分支按脚本结果选择路径，是复杂流程验证的基础路径。

## Sub-features

- `condition-config` 条件控制默认生成 2 个条件分支 + 1 个 `其他情况`（else）分支；每个条件分支侧栏含 `优先级` 与 `条件表达式`，点击 `编辑` 打开 `条件配置` 弹窗（可视化条件构建器 + `高级配置` 脚本模式）。
- `condition-script-return` 条件脚本 `def run(request){ return <布尔表达式> }` 决定是否命中该分支；`编译验证` 成功提示 `脚本编译成功`。
- `condition-else-fallback` 所有条件分支都不命中时走 `其他情况` 分支；`其他情况` 分支没有条件脚本。
- `condition-branch-child` 分支容器节点下方有独立连接线加号，可在分支内部添加其他节点（如审批节点），分支内节点只在该分支被选中时执行。
- `condition-add-branch` 条件节点卡片内 `添加条件分支` 可新增分支；优先级按顺序排列。
- `parallel-config` `并行控制` 默认 2 个并行分支，`添加并行分支` 追加；并行分支全部执行后再汇聚。
- `inclusive-config` `包容控制` 默认 2 个包容分支 + else，`添加包容分支` 追加；每个包容分支有 `条件表达式`，命中多个分支时并行执行命中的分支。
- `manual-config` `人工控制` 默认 2 个分支，卡片按钮实际文案是 `添加条件分支`（复用条件分支文案），新分支标题默认 `人工分支节点`；分支标题可编辑（铅笔图标，输入框 `请输入标题名称`），运行时由审批动作弹窗中的人工节点选择（manualNode）决定走向。
- `router-config` `路由节点` 侧栏 `路由表达式`，默认脚本返回开始节点（`request.getStartNode().getId()`）；`编辑` 打开 `路由配置` 弹窗，脚本返回目标节点 ID。
- `delay-config` `延迟节点` 侧栏 `延迟时间类型`（秒/分/时/天）与 `延迟时间`，默认 5 秒；保存后到期自动流转。
- `notify-config` `抄送节点` 复用操作人加载、待办标题和异常配置；审批后生成抄送记录，可在「我的抄送」查看。
- `handle-config` `办理节点` 与审批节点策略大体一致，按钮配置侧重自定义按钮（`自定义按钮`）。
- `trigger-config` `触发节点` 侧栏 `触发表达式`，默认脚本打印 `hello trigger node.`；`编辑` 打开 `触发配置` 弹窗。
- `subprocess-config` 添加 `子流程节点` 后点击标题 `子流程`。侧栏包含 `子流程表达式`、`结果判定脚本`、`创建后并提交`、`展示主流程记录`、`允许重置子流程` 与 `异常配置`；默认脚本 `request.toCreateRequest()` 创建子流程，结果脚本等待全部子流程结束。
- `subprocess-reset` 开启 `允许重置子流程` 且子流程汇聚完成后，主流程下游待办的详情会携带 `resetSubProcess` 能力；复跑时在浏览器观察主流程办理所触发的详情响应，核对同一实例的 `resetSubProcess=true`。PC 审批界面没有独立的重置按钮，实际重置见 [子流程重置接口](../../verify-flow-engine-api/features/sub-process-reset.md)。
- `condition-execution` 已保存并启用的条件流程按表单字段值走不同分支：命中分支会生成分支内节点待办，未命中则直接进入 else 路径结束。

## How to get to it (user POV)

- 设计器 `流程设计` Tab 画布：悬停连接线加号 → 选择节点类型；分支容器节点内自带 `添加条件分支` 等链接。
- 节点配置在右侧栏 `基础配置`；脚本字段点击 `编辑` 打开脚本弹窗。
- 发起/审批流程在 `待办中心`，流程记录显示实际经过的节点。

## Driving it with control-flow-engine

### 全程复跑

在仓库根目录按 [SKILL.md](../SKILL.md) 准备 `scripts/server.jar`、Chrome 与 `playwright-core`。下列命令自动启动独立实例，执行健康检查及全部设计器页面，再清理本次实例。各页共用一次运行，重复执行需更换 `--run-id`。

```bash
.claude/skills/verify-flow-engine/scripts/designer.mjs --run-id pc-designer-final --port 19461
```

先按金额分别命中首分支和兜底路径，按同一实例编码核对已办明细。再由管理员创建并发起独立流程，逐条办完并行、包容和人工分支，检查定时流转、触发日志、抄送、路由、办理与子流程汇聚。人工选择后的下游选人交互另见[审批操作](./approval-actions.md)。

检查 `artifacts/verify-flow-engine/pc-designer-final/summary.json` 的 `status=passed`、`cleaned=true`。本页在同级 `complex-routing-flows/` 目录留存动作前后截图和无障碍快照，重点核对 `yes-已办详情核对分支`、`no-已办详情核对分支`、`并行-已办`、`包容-已办`、`人工-已办`、`触发输出.txt`、`抄送列表`、`路由直接到办理`、`子流程重置能力.json`、`主流程已办`。

### 逐步操作

以下命令用于单步观察，使用单独启动并通过健康检查的 `proof` 实例。

**操作前提**

- 已完成 [`workflow-design-form.md`](./workflow-design-form.md)、[`workflow-design-canvas.md`](./workflow-design-canvas.md)，`verify-config` 已保存（含一个发起人设定审批节点、一个条件控制、第一个条件分支脚本 `amount == 'yes'`、分支内一个审批节点），当前设计面板已关闭。
- 需要干净数据库时使用新的 `run-id` 重新执行前置步骤。

- **确认 verify-config 已启用。**
  - 新建的 `verify-config` 保存后默认为 `启用`，无需再点启用；先用 snapshot 或列表文本确认状态为 `启用`。
  - 若列表显示 `禁用`（例如从旧文件导入），再执行 `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "禁用" --index 0 --run-id proof`，等待 `确认要启用吗？` 后点击 `确定`。
- **切换到 user1 并发起满足条件的流程（金额 = yes）。**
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
- **其他分支和节点的单步观察入口（完整复跑另行创建专用流程）。**
  - 编辑 `verify-config` → `流程设计` Tab；在画布上分别通过连接线加号添加 `并行控制`、`包容控制`、`人工控制`、`路由节点`、`延迟节点`、`抄送节点`、`办理节点`、`触发节点`、`子流程节点`。
  - 点击各节点标题，按 [`workflow-design-canvas.md`](./workflow-design-canvas.md) 的标签表检查右侧栏字段并截图到 `artifacts/verify-flow-engine/proof/complex-routing/`。
  - `路由节点`、`触发节点`、`子流程节点` 的脚本 `编辑` 分别打开 `路由配置`、`触发配置`、`子流程配置`；单步检查时直接关闭设计面板丢弃改动。

### 运行结果核对

| 路径 | 操作与结果 |
|---|---|
| 条件 | 首分支条件为金额字符串等于 `yes`，第二分支返回 `false`。金额为 `yes` 时同一实例有开始和两条审批已办，金额为 `no` 时仅有开始和一条审批已办。 |
| 并行与包容 | 各分支内添加审批节点，包容的两个条件均为真。每条流程先出现两条待办，办理后依次剩一条、零条，已办中按实例编码查到三条。 |
| 人工 | 修改分支标题，发起时选择采购审批，办理后按实例查到开始和审批。 |
| 延迟、抄送、触发、路由与办理 | 设置延迟三秒，观察本次服务器新增的触发输出，再在「我的抄送」和「我的待办」核对相同实例编码。路由返回办理节点的 ID，跳过中间审批，办理后已办中不应出现被跳过的审批。 |
| 子流程 | 子单单独建模，从其导出文件读取开始动作 ID。在主单选择自动提交、展示主流程记录、允许重置。子单办理后主单才进入下游，核对两笔不同实例的表单内容和主单重置能力。 |

## Gotchas

- 条件分支默认有 2 个分支和一个 else；`条件分支节点` 的 `默认条件（允许执行）` 也是 true，会命中第一个分支，要验证 else 路径，两个条件表达式都须返回 false。
- 条件脚本的 `// @CUSTOM_SCRIPT` 标记和 CodeMirror `fill --selector ".ant-modal .cm-content"` 规则与画布一节相同；`return true` 才是命中。
- 画布缩放、平移会改变可见的连接线数量和顺序。点击适应画布，再按 `data-from` 核对所选分支的节点 ID。
- 审批弹层异步渲染；点击 `通过` 后先 `wait --text "审批通过"` 再填充 `请输入审批意见`，否则会报 `no visible element`（审批意见非必填时点击 `确定` 仍可提交，但会丢失意见）。
- `请选择操作人` 弹窗根据最大可选人数和候选人员变化。完整复跑设置上限 1，核对单选项 `张三(2)`。
- 并行、包容流程均配置两个审批分支并逐个办结。人工流程将首分支改名为「采购审批」，在「请选择下级节点」单选，核对只生成一条待办。
- `路由节点` 脚本返回的是节点 ID（默认返回开始节点 ID），不是节点名称；目标节点必须存在于当前流程中。
- `延迟节点` 默认 5 秒；轮询等待时不要用固定 `sleep` 当作流转完成证明，应等待下游待办或流程记录变化。
- `特殊节点` 中 `抄送节点` 需要配置操作人脚本，默认返回流程创建者；抄送记录在 `我的抄送` 查看，种子数据下该 Tab 为空是正常的。
- `子流程节点` 在画布上显示 `子流程`。默认脚本 `request.toCreateRequest()` 会创建当前流程类型的新实例，可能递归；验证子流程应配置为另一个已启用的目标流程，并注意 `最大嵌套深度`（默认 10）。
- 无表单数据会触发 `Required field formData cannot be empty`。分支和特殊节点样例均使用 `内容` 字段传入非空值。
