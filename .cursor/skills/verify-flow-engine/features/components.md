# 前端组件与审批交互

> 模块 flow-frontend · 范围为前端组件与审批交互 · 前置见[运行说明](../SKILL.md)。

集成方在 PC 或移动应用嵌入流程视图、设计器及审批组件，用户在这些组件中选择流程、查看表单和提交审批。

## Sub-features

- `core` 网络、脚本解析与视图注册。
- `presenter` 意见、拦截器、预检计划、记录切换与分组选人。
- `designer` 表单、脚本、节点与导入。
- `clients` PC 与移动审批组件。

## How to get to it (user POV)

从前端工作区的 packages 选择 core、approval-presenter、design、PC 或移动组件。实际使用入口见 [PC](../../../../.claude/skills/verify-flow-engine/features/README.md) 与[移动端](../../../../.claude/skills/verify-flow-mobile/features/README.md)。

## Driving it with verify-libraries

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-components --scope frontend
```

在仓库根目录执行。命令运行该层所有用例，在 `artifacts/verify-libraries/lib-components/suites.json` 中按 `feature=components` 读取源文件与逐条结果。重复执行请更换编号。

| 场景 | 代表性测试类或包 | 预期结果 |
|---|---|---|
| 网络、脚本解析与视图注册 | `flow-core` | 请求配置、脚本转换和插件注销有对应测试。 |
| 意见、拦截器、预检计划、记录切换与分组选人 | `flow-approval-presenter` | 空选、上限、批量审批及单条表单切换分别检查。 |
| 表单、脚本、节点与导入 | `flow-design` | 检查条件和路由、按钮样式、权限、子流程配置与导入解析。 |
| PC 与移动审批组件 | `flow-pc-approval`、`flow-mobile-approval` | 核对单人免选、合并弹窗、批量失败、减签、人工选择和自定义按钮。 |

## Gotchas

按 Git 已跟踪的测试文件逐包执行，包含默认测试命令没有调用的 flow-icons。部分 UI、表单和图标包只提供示例算术断言，其结果不能证明组件渲染正确。浏览器失败按实际功能保留。
