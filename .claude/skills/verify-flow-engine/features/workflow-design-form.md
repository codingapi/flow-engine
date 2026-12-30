# 流程配置：基本信息与表单设计

> 模块：PC 端流程设计 · 范围：基本信息、发起范围与主子表 · 前置：[验证索引](./README.md)

设计器的「基本信息」和「表单设计」两个 Tab 完成流程标题/备注/编码、发起人范围脚本、主表字段与子表配置，点击 `保存` 后写入流程列表。

## Sub-features

- `basic-info` 基本信息表单包含 `流程标题`、`流程备注`、`流程编码`；新建时流程编码自动生成随机值，标题为空。
- `initiator-range-script` 发起配置的 `发起人范围` 显示脚本标题预览，点击 `编辑` 打开 `发起人员配置` 弹窗；新建流程默认显示可视化的 `类型` 选择。点 `高级配置` 后在 CodeMirror 中编写自定义脚本。
- `script-edit-compile` 高级脚本必须保留 `// @CUSTOM_SCRIPT` 标记；`编译验证` 成功时提示 `脚本编译成功`，`确认` 后预览显示 `// @SCRIPT_TITLE` 的标题。
- `form-basic` 表单设计头部 `表单信息` 包含 `表单名称`、`表单编码`，主表区块标题为 `主表:<表单名称>`。
- `field-add` `添加字段` 打开 `编辑字段` 弹窗：字段名称、字段编码、字段类型、是否必填、是否隐藏、输入提示信息、默认值、提示信息、帮助提示、附加属性（`添加属性`）。
- `field-types` 字段类型下拉可选：`字符串`、`布尔值`、`整数`、`长整数`、`小数`、`日期格式`。
- `field-row-ops` 字段表格列：字段名称、字段编码、字段类型、数据类型、是否为空、是否隐藏、输入提示、属性数量、操作；行操作为 `编辑`、`↑`、`↓`、`删除`。
- `subtable-add` `添加子表` 弹窗包含 `子表名称`、`子表编码`，确认后生成名为 `子表:<名称>` 的子表 Tab，Tab 内表格带 `删除子表` 与 `添加字段`。
- `form-import-entry` 主表工具区在注册了导入表单插件视图时提供 `导入表单` 入口。选择 `请假申请表单` 并确认导入，应出现 `请假原因` 和 `请假天数`。
- `workflow-save` 设计器头部 `保存` 提交当前配置，成功提示 `流程已经保存.`，流程列表或再次打开可见更新。

## How to get to it (user POV)

- 管理员登录后进入 `流程设计`（`#/design`），点击 `创建流程` 打开空白 `流程设计面板`；或点击某行 `编辑` 打开已有流程。
- 设计面板默认停留 `基本信息` Tab；顶部 Tab：`基本信息`、`表单设计`、`流程设计`、`更多参数`。
- 表单设计里字段行 `编辑` 打开同一 `编辑字段` 弹窗；子表以独立 Tab 展示，有自己的 `删除子表` 与 `添加字段` 按钮。

## Driving it with control-flow-engine

### 全程复跑

在仓库根目录按 [SKILL.md](../SKILL.md) 准备 `scripts/server.jar`、Chrome 与 `playwright-core`。下列命令自动启动独立实例，执行健康检查及全部设计器页面，再清理本次实例。各页共用一次运行，重复执行需更换 `--run-id`。

```bash
.claude/skills/verify-flow-engine/scripts/designer.mjs --run-id pc-designer-final --port 19461
```

先导入请假模板核对名称、编码及字段，关闭不保存。随后创建 `verify-config`，编译发起脚本、逐种新建字段、调整顺序、编辑附加属性、删除临时字段与子表。刷新后重开核对备注、金额和明细。

检查 `artifacts/verify-flow-engine/pc-designer-final/summary.json` 的 `status=passed`、`cleaned=true`。本页在同级 `workflow-design-form/` 目录留存动作前后截图和无障碍快照，重点核对 `选择请假模板`、`导入表单后`、`字段类型`、`字段属性`、`重开确认表单`。

### 逐步操作

以下命令用于单步观察，使用单独启动并通过健康检查的 `proof` 实例。

**操作前提**

- 全新实例（`--run-id proof`，`http://127.0.0.1:19090`），`doctor` 通过，使用 `admin/admin` 登录。
- 命令可按顺序执行；会创建一条 `verify-config` 流程，后续画布/版本/复杂流程特性沿用该流程。

- **登录并打开流程设计。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "身份标识验证流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "创建流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
- **填写基本信息。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "流程标题" --value "验证配置流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "流程备注" --value "流程配置验证" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "流程编码" --value "verify-config" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-form/basic.txt --run-id proof`
  - 结果：`流程标题`、`流程备注`、`流程编码` 显示填入值。
- **编辑发起人范围脚本并验证编译。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click-in --label "发起人范围" --text "编辑" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "发起人员配置" --run-id proof`
  - 新建流程的内置脚本默认进入可视化配置视图；先点 `高级配置` 切到 CodeMirror：`.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "高级配置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "document.querySelectorAll('.ant-modal .cm-content').length > 0" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --selector ".ant-modal .cm-content" --value $'// @CUSTOM_SCRIPT\n// @SCRIPT_TITLE 任意用户\n// @SCRIPT_META {"type":"any"}\ndef run(request){\n    return request.getCurrentOperator().getUserId() > 0\n}' --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "编译验证" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "脚本编译成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-form/script-compiled.png --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确认" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "发起人员配置" --absent --run-id proof`
  - 结果：`发起人范围` 行显示脚本标题 `任意用户` 与 `编辑` 按钮。
- **打开表单设计并添加字段。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "表单设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "表单信息" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "表单名称" --value "验证表单" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "表单编码" --value "verify-config" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "添加字段" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "编辑字段" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "字段名称" --value "金额" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "字段编码" --value "amount" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "字段类型" --value "字符串" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "是否必填" --value on --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "主表:验证表单" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-form/form-field.txt --run-id proof`
  - 结果：字段表格出现 `金额`、`amount`、`字符串`、`必填` 行。
- **添加子表。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "添加子表" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "添加子表" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "子表名称" --value "明细" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser field --label "子表编码" --value "detail" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "子表:明细" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/workflow-form/subtable.png --run-id proof`
  - 结果：表单设计出现 `tab "子表:明细"`（及对应表格标题）与 `删除子表`、`添加字段`。
- **保存流程。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "保存" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程已经保存." --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-form/list-after-save.txt --run-id proof`
  - 结果：列表出现 `验证配置流程` / `verify-config` 行。

## Gotchas

- 新建流程的 `流程编码` 自动生成随机字符串；要固定编码为 `verify-config` 必须手动填写。
- 新建流程的 `表单编码` 初始为空；主表工具栏（`添加字段`、`添加子表`、`导入表单`）只在 `表单编码` 非空后渲染，必须先填写 `表单编码`。
- 新建流程保存后列表状态默认为 `启用`；只有列表显示 `禁用` 时才需要点击状态链接启用。
- 表单字段的 `是否必填`/`是否隐藏` 是 AntD Switch，`browser field --value on/off` 可切换；`字段类型` 是下拉框，必须用中文选项文本（`字符串` 等）。
- `添加字段`、`编辑字段` 弹窗标题都是 `编辑字段`；同一时间打开多个弹窗时，`确定` 会匹配到多个，需先关闭旧弹窗或用 `--index`。
- 高级脚本编辑器是 CodeMirror contenteditable，页面里还有多个同名 `textbox ""`；必须用 `fill --selector ".ant-modal .cm-content"` 定位，不能用 `--name ""`。新建流程的内置 `发起人范围` 脚本默认打开可视化视图（`类型` 下拉），必须先点 `高级配置` 才会出现 `.cm-content`。
- 工具栏按钮可见文本为 `编译验证`，无障碍名称可能是 `编译并验证脚本`；按可见文本 `--text "编译验证"` 点击即可。
- `// @CUSTOM_SCRIPT` 标记缺失时，弹窗会切回普通配置视图；脚本标题显示在 `发起人范围` 预览中，取自 `// @SCRIPT_TITLE`。
- `发起人范围` 槽位收到的 `request` 是 `GroovyWorkflowRequest`，只提供 `getCurrentOperator()` / `getWorkflow()`；不能调用人员加载脚本的 `getCreatedOperatorKey()`（编译能通过，但发起时运行期报 `MissingMethodException`）。默认脚本是 `return true`。
- 保存后按钮可能不再改变，但成功提示文案是 `流程已经保存.`（带英文句点）；保存后设计面板不会自动关闭。
- 子表以 Tab 展示而非区块；`删除子表` 在子表 Tab 的表格工具栏中，会弹 `确认要删除子表吗？`；字段行 `↑`/`↓`/`删除` 同名链接很多，执行前先限定行或使用 `--index`。
