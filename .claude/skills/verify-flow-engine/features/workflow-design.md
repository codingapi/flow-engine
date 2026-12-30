# 流程设计

> 模块：PC 端流程设计 · 范围：流程列表与定义管理 · 前置：[验证索引](./README.md)

流程设计页列出流程定义，支持创建与编辑流程；设计器内包含基本信息、表单设计、流程画布与版本列表，并提供导入/导出入口和启停确认。

## Sub-features

- `design-list` 流程列表展示流程标题、流程描述、流程编码、创建时间、更新时间、状态与操作；工具栏有 `流程模拟`、`导入流程`、`创建流程`。
- `design-toggle-confirm` 点击状态列 `启用` 弹出 `确认要禁用吗？` 确认框；取消不改变状态，确认后可再启用，刷新列表核对每次变化。
- `design-delete` 删除由编码冲突生成的副本，刷新后仍可按原编码打开设计面板。
- `design-create-open` 点击 `创建流程` 打开空白设计面板，默认生成随机流程编码。
- `design-edit-open` 点击行内 `编辑` 打开`身份标识验证流程`的设计面板，展示基本信息。
- `design-form-tab` `表单设计` Tab 展示主表名称/编码、字段行与 `添加字段`/`添加子表`/`导入表单`。
- `design-canvas-tab` `流程设计` Tab 展示画布节点、缩放比例与 `版本共N条` 入口。
- `design-versions` 点击 `版本共N条` 展开版本列表（`当前` 标记、版本时间、`编辑`）；`版本另存` 展开版本名称气泡表单。
- `design-import-open` 点击 `导入流程` 打开「流程导入」弹窗，包含文件选择与说明。
- `design-export` 设计器头部 `导出流程` 触发下载 `workflow_<id>.json`。

## How to get to it (user POV)

- 首页点击 `流程设计`，或直接打开 `http://127.0.0.1:19090/#/design`（需先登录）。
- 列表工具栏：`流程模拟`（新开 `#/mock`，页面与按钮对所有登录用户可见，mock 接口只接受流程管理员）、`导入流程`、`创建流程`。
- 列表行状态：`启用` / `禁用`（当前状态文案，点击切换并弹确认）；操作列：`编辑`、`删除`。
- 设计器 Tab：`基本信息`、`表单设计`、`流程设计`、`更多参数`；头部：`导出流程`、`重置流程`、`保存`、`版本另存`、`关闭`。

## Driving it with control-flow-engine

### 全程复跑

在仓库根目录按 [SKILL.md](../SKILL.md) 准备 `scripts/server.jar`、Chrome 与 `playwright-core`。下列命令自动启动独立实例，执行健康检查及全部设计器页面，再清理本次实例。各页共用一次运行，重复执行需更换 `--run-id`。

```bash
.claude/skills/verify-flow-engine/scripts/designer.mjs --run-id pc-designer-final --port 19461
```

用 `admin` 打开首页的「流程设计」，检查种子流程和版本气泡。取消禁用时状态保持启用。在新建样例上完成启停、刷新确认和删除导入副本，验证原流程仍可打开。

检查 `artifacts/verify-flow-engine/pc-designer-final/summary.json` 的 `status=passed`、`cleaned=true`。本页在同级 `workflow-design/` 目录留存动作前后截图和无障碍快照，重点核对 `流程列表`、`种子表单`、`种子版本列表`、`删除导入副本后刷新`、`启用后刷新-*`。

### 逐步操作

以下命令用于单步观察，使用单独启动并通过健康检查的 `proof` 实例。

**操作前提**

- 全新实例，`doctor --run-id proof` 通过；使用管理员 `admin/admin` 登录（`user1` 也能访问设计页与看到 `流程模拟` 按钮，但 mock 接口需流程管理员，普通用户打开后为空白页）。
- 以下步骤只读查看设计器，不点击 `保存`、`重置流程`、`确认删除`，避免修改种子流程。

- **登录管理员并打开流程列表。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "身份标识验证流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-design/list.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-design/list.png --run-id proof`
  - 结果：快照出现 `流程模拟`、`导入流程`、`创建流程` 按钮；表格行包含 `身份标识验证流程`、`identity-demo`、`启用`、`编辑`、`删除`。
- **观察启停确认（不确认）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "启用" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认要禁用吗？" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：出现确认框与 `取消`/`确定` 按钮，流程状态尚未改变。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认要禁用吗？" --absent --run-id proof`
- **打开创建流程面板。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "创建流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：出现 Tab `基本信息`/`表单设计`/`流程设计`/`更多参数`，按钮 `导出流程`/`重置流程`/`保存`/`版本另存`/`关闭`，`textbox "流程标题"` 为空，`textbox "流程编码"` 为自动生成的随机值。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --absent --run-id proof`
- **打开种子流程编辑面板。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "编辑" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：`textbox "流程标题" = "身份标识验证流程"`、`textbox "流程编码" = "identity-demo"`，Tab 停留在 `基本信息`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-design/designer-basic.png --run-id proof`
- **表单设计 Tab。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "表单设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "主表:身份标识验证流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-design/form.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-design/form.png --run-id proof`
  - 结果：`textbox "表单名称"`、`textbox "表单编码"` 有值，出现 `导入表单`、`添加子表`、`添加字段` 按钮，字段行含 `申请事项`、`备注` 及 `编辑`/`↑`/`↓`/`删除` 链接。
- **流程设计 Tab 与版本列表。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "版本共1条" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：画布文本包含 `开始节点`、`审批节点`、`结束节点`、`100%`、`版本共1条`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "版本共1条" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "版本名称：" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-design/versions.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-design/versions.png --run-id proof`
  - 结果：版本面板出现 `当前` 标记与 `编辑` 链接。
- **版本另存气泡（不提交）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "版本另存" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role textbox --name "版本名称" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：出现 `textbox "版本名称"` 与 `确定`/`取消` 按钮。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --role textbox --name "版本名称" --absent --run-id proof`
- **打开导入弹窗（不提交）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "导入流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-design/import.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-design/import.png --run-id proof`
  - 结果：弹窗标题 `流程导入`，出现 `流程导入说明`、`流程设计文件`、`选择文件` 按钮与 `取消`/`导入` 按钮。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "取消" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程导入" --absent --run-id proof`
- **导出流程。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "编辑" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "导出流程" --download --run-id proof`
  - 结果：命令打印 `downloaded: ${TMPDIR:-/tmp}/flow-engine-verify/proof/downloads/workflow_<id>.json`，页面不弹提示。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`

## Gotchas

- 状态列显示的是当前状态文案 `启用`；点击它弹出的是 `确认要禁用吗？`，确认后状态变为 `禁用` 且链接文案变为 `禁用`，再次点击弹出 `确认要启用吗？`。不要在种子流程上确认禁用后忘记恢复。
- `删除` 会修改种子流程数据；`编辑` 只打开设计器，不点 `保存` 不会持久化。只读验证时打开设计器后点 `关闭`，不要点 `保存`、`重置流程`、`版本另存` 的确认。删除流程前会弹确认框。
- 设计面板和列表页同时存在 `编辑` 链接（列表行操作、基本信息里的发起人范围 `编辑`、字段行 `编辑`、版本 `编辑`）；用快照确认上下文后配合 `--index`，或先限定在抽屉/列表操作。
- `创建流程` 打开的面板里流程编码是自动生成的随机字符串，流程标题为空；本页逐步操作保持只读边界，完整创建与保存路径见 [`workflow-design-form.md`](./workflow-design-form.md)。
- 画布节点/分支/策略、更多参数见 [`workflow-design-canvas.md`](./workflow-design-canvas.md)；版本重命名/切换/删除、导入/导出/重置的完整路径见 [`workflow-versions-io.md`](./workflow-versions-io.md)。
- `版本另存` 是头部按钮下的气泡表单，不是 Modal；`重置流程` 会打开标题为 `重置导入` 的弹窗，只允许导入与当前流程同编码的 JSON，属于破坏性操作。
- 表单字段行的 `↑`、`↓`、`删除` 是链接，每行一组，同名匹配会命中多个。
- `导出流程` 调用下载接口，文件名格式 `workflow_<id>.json`；需用 `browser click ... --download` 才能捕获并落到 run 的 `downloads/` 目录，否则文件进入默认 `~/Downloads`。
- `流程模拟` 按钮通过 `window.open('/#/mock')` 新开标签页；直接打开 `/#/mock` 更可控。按钮所有登录用户都可见，权限在 mock 接口侧按流程管理员角色校验，普通用户看到空白页和短暂 `Access denied to operation: <姓名>` toast。
- 导入弹窗是 `流程导入`，标题与列表工具栏按钮 `导入流程` 文案不同；提交按钮是 `导入`，文件选择按钮是 `选择文件`。
