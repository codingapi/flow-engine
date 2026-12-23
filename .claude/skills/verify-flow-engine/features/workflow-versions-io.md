# 流程配置：版本、导入导出与导出文件

流程设计器支持版本另存、版本列表（重命名/切换/删除）、导出 JSON、导入 JSON（编码冲突时生成新编码）和重置导入（覆盖当前流程全部版本）。

## Sub-features

- `version-save-as` 头部 `版本另存` 打开气泡表单 `版本名称`，确认后提示 `版本已保存`。
- `version-list` 画布左上角 `版本共N条` 打开版本气泡列表：显示 `版本名称：<name>`、`当前` 标记、版本时间、操作 `编辑`/`删除`/`切换`。
- `version-rename` 版本条目 `编辑` 变为内联输入框（`请输入版本名称`）；确定后提示 `保存成功`。
- `version-switch` `切换` 弹出 `确认要切换到该版本吗？`，确认后画布加载该版本内容并更新 `当前` 标记。
- `version-delete` `删除` 删除非当前版本（当前版本不显示删除或不可删除）。
- `workflow-export` 头部 `导出流程` 调用导出接口，下载 `workflow_<流程ID>.json`；无页面提示。
- `workflow-import` 列表 `导入流程` 打开 `流程导入` 弹窗：文件选择（json）、导入说明、选中文件后预览 `流程名称`/`流程编码`；编码已存在时弹出 `确认导入流程`，确认后提示 `流程已导入成功` 并生成新流程编码。
- `workflow-reset-import` 设计器头部 `重置流程` 打开 `重置导入` 弹窗，只接受与当前流程编码一致的 JSON；再次确认 `确认重置导入` 后提示 `流程已导入成功`。

## How to get to it (user POV)

- 版本操作在设计面板头部 `版本另存` 与画布左上角 `版本共N条`。
- 导出/重置在任意设计面板 Tab 的头部。
- 导入在流程设计列表工具栏（`流程模拟` 右侧）。

## Driving it with control-flow-engine

Preconditions:

- 已完成 [`workflow-design-form.md`](./workflow-design-form.md) 与 [`workflow-design-canvas.md`](./workflow-design-canvas.md)，`verify-config` 已保存且关闭面板。
- 使用 `browser click ... --download` 时，导出文件被写入 `${TMPDIR:-/tmp}/flow-engine-verify/proof/downloads`；该目录记录在 `${TMPDIR:-/tmp}/flow-engine-verify/proof/state.json` 的 `downloadsDir`。

- **打开 verify-config 并版本另存。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "编辑" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "版本另存" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "版本名称" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --selector ".ant-popover input" --value "v1-branch" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "版本已保存" --run-id proof`
- **打开版本列表、重命名并切换。**
  - 先切到画布 Tab（`版本共N条` 只在该 Tab 渲染）：`.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role tab --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "开始节点" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "版本共" --partial --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "当前" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-versions/versions.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "编辑" --within ".ant-popover:not(.ant-popover-hidden)" --index 0 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --selector ".ant-popover input" --value "v1-branch-renamed" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "确定" --within ".ant-popover:not(.ant-popover-hidden)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "保存成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --text "切换" --within ".ant-popover:not(.ant-popover-hidden)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认要切换到该版本吗？" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确定" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --js "[...document.querySelectorAll('.ant-popover:not(.ant-popover-hidden)')].some(e => /v1-branch-renamed\\s*当前/.test(e.innerText))" --run-id proof`
  - 结果：版本列表重绘，被切换版本带 `当前` 标记；列表刷新是异步的，刚点完 `确定` 时 `当前` 标记可能还留在旧条目上。
- **导出流程 JSON。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "导出流程" --download --run-id proof`
  - 结果：命令等待 `Browser.downloadProgress` 完成后打印 `downloaded: <downloadsDir>/workflow_<流程ID>.json`，开头为 `{"format":"flow-engine-workflow","schemaVersion":1,...}`。
  - 若需重新查看落盘文件：`ls -t "${TMPDIR:-/tmp}/flow-engine-verify/proof/downloads"/workflow_*.json | head -1`。
- **导入流程并处理编码冲突。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "关闭" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --absent --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "导入流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser upload --path "$(ls -t "${TMPDIR:-/tmp}/flow-engine-verify/proof/downloads"/workflow_*.json | head -1)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程名称" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-versions/import-preview.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认导入流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确认导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程已导入成功" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/workflow-versions/imported-list.txt --run-id proof`
  - 结果：列表新增一行 `验证配置流程`，编码为自动生成的新编码（不再等于 `verify-config`）。
- **重置导入（覆盖当前流程）。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role link --name "编辑" --index 1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程设计面板" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "重置流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "重置导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser upload --path "$(ls -t "${TMPDIR:-/tmp}/flow-engine-verify/proof/downloads"/workflow_*.json | head -1)" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "重置导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "确认重置导入" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "确认重置" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "流程已导入成功" --run-id proof`

## Gotchas

- `版本另存` 是气泡不是 Modal；输入框可访问名在气泡展开后可能是 `版本名称` 或 `请输入版本名称`，直接 `browser fill --selector ".ant-popover input"` 最稳。
- 版本列表里的 `确定`/`确定` 是链接样式（`<a>`），`--role button --name "确定"` 可能匹配不到；用 `--text "确定" --within ".ant-popover:not(.ant-popover-hidden)"`。
- 版本另存保存的是**当前版本已持久化的内容**：画布改动后先点 `保存`，再 `版本另存`，否则新版本仍是旧内容。
- 在 proof 中两个版本间来回 `切换` 后立即 `导出流程` 均成功，文件名与 JSON `workflow.id` 保持不变；探索阶段曾遇到切换后导出返回 `notFound.workflow.definition`，遇到时关闭面板再从列表 `编辑` 重新打开流程即可恢复。
- `切换` 版本会把流程状态变成 `禁用`（版本快照与导出 JSON 中 `enable` 为 `false`）；切换后要执行流程，需关闭面板并在列表点击状态链接重新启用。
- 导出文件落到助手配置的下载目录需要点击时加 `--download`：该参数会保持一个 browser-level CDP 会话并在下载完成后返回路径；不加 `--download` 时 Chrome 会使用默认 `~/Downloads`。`browser start` 只记录 `downloadsDir`，不再全局改写下载目录。
- 导入编码冲突时不会失败，而是先弹 `确认导入流程`，确认后用后端自动生成的新编码创建一条独立流程；新流程默认状态可能是 `禁用`，要启用需在列表切换。
- `重置导入` 是破坏性操作：要求上传文件编码与当前流程完全一致，且会覆盖当前流程的全部版本和配置；验证时使用刚导出的同一文件。
- `重置流程` 的弹窗标题是 `重置导入`，确认框按钮是 `确认重置`（不是 `确认重置导入`）。