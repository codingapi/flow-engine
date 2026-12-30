# 设计模板、启停与版本

> 模块为示例应用 REST 接口，范围为设计模板、启停与版本。前置见[验证说明](../SKILL.md)。

流程管理员创建含自定义动作的定义，管理版本并移除验证定义。

## Sub-features

- `design-new` 生成空流程、节点模板与自定义按钮。
- `design-state` 按编码读取元数据，核对下拉选项与启停状态。
- `design-version` 另存版本、重命名、切换、删除非当前版本。
- `design-remove` 删除流程后同时核对编码与加载结果。

## How to get to it (user POV)

- 创建使用 `POST /api/cmd/workflow/create`、`POST /api/cmd/workflow/create-node`、`POST /api/cmd/workflow/create-custom-action`、`POST /api/cmd/workflow/save`。
- 查看 `GET /api/cmd/workflow/meta`、`GET /api/query/workflow/options`、`GET /api/query/workflow/list`，通过 `POST /api/cmd/workflow/changeState` 启停。
- 通过 `GET /api/query/workflow/versions` 获取版本 ID。使用 `POST /api/cmd/workflow/updateVersionName`、`POST /api/cmd/workflow/changeVersion`、`POST /api/cmd/workflow/deleteVersion`，最后 `POST /api/cmd/workflow/remove`。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-workflow-design --feature workflow-design --port 19452
```

1. 按当前 `NodeType` 每项生成节点，验证类型与 ID，核对条件、包容、并行、人工控制节点的默认分支。新建开始与结束节点间带审批的流程，附加自定义动作并回读动作 ID。
2. 按编码读取元数据和下拉选项，停用再启用，每次复查列表中的 `enable`。
3. 另存「备选版」并修改标题，核对当前版本后更名「正式版」。直接删当前版本必须得到 `execution.workflowVersion.removeError`。
4. 切回旧版本，核对标题恢复，再删除非当前版本。移除流程后编码不存在，按原 ID 加载返回 `notFound.workflow.definition`。

按 `artifacts/verify-flow-engine-api/api-workflow-design/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

元数据查询使用流程编码，版本列表使用流程 ID，版本命令使用版本 ID。节点模板返回成功只证明可构造，执行行为由实际流程和框架测试另行核实。
