# 发起与审批动作

流程参与人可以按流程编码发起新流程、提交开始节点把待办投给指定审批人（可携带身份），
查看审批待办详情与可执行动作，并在审批节点执行通过动作，使记录进入已办、流程完成。

## Sub-features

- `start-create` 按流程编码与表单数据创建流程记录，返回开始节点记录 id。
- `start-detail` 查看开始节点待办详情，包含 `nodeType=START` 与可执行动作列表。
- `start-submit` 提交开始节点通过动作，为发起人指定的审批人生成审批待办。
- `approval-detail` 审批人查看审批待办详情，表单数据与动作列表正确。
- `approval-pass` 审批人执行通过动作，流程结束且记录状态变为已办/已完成。

## How to get to it (user POV)

- 发起流程：`POST /api/cmd/record/create?operatorId=<发起人id>`
- 开始节点详情：`GET /api/cmd/record/detail?id=<recordId>&operatorId=<操作人id>`
- 执行动作：`POST /api/cmd/record/action?operatorId=<操作人id>`
- 查看审批待办：`GET /api/query/record/todo?operatorId=<审批人id>&current=1&pageSize=100`
- 流程设计读取节点/动作 id：`GET /api/cmd/workflow/load?id=<workflowId>`

## Driving it with flow-verify

Preconditions:

- 已执行 `$FV launch` 且 `$FV doctor` 返回 `DOCTOR OK`。
- 已执行 `$FV login admin admin`；定义 `FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh` 与 `E=$($FV evidence-dir)`。
- 种子流程 `identity-demo` 存在且当前临时库中 `user1` 已有至少一条种子审批待办（全新库为 2 条）。
- 后续步骤会新增一条已完成的流程实例；在全新临时库上运行。

- **读取流程与节点/动作 id。**
  ```bash
  ADMIN_ID=$($FV user-id admin); U1=$($FV user-id user1); WID=$($FV workflow-id identity-demo)
  $FV capture start-wf-load GET "/api/cmd/workflow/load?id=$WID"
  START_ACTION_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; n=next(n for n in d["nodes"] if n["type"]=="START"); print(next(a["id"] for a in n["actions"] if a["type"]=="PASS"))' "$E/start-wf-load.response.json")
  APPROVAL_NODE_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(next(n["id"] for n in d["nodes"] if n["type"]=="APPROVAL"))' "$E/start-wf-load.response.json")
  APPROVAL_PASS_ACTION_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; n=next(n for n in d["nodes"] if n["type"]=="APPROVAL"); print(next(a["id"] for a in n["actions"] if a["type"]=="PASS"))' "$E/start-wf-load.response.json")
  ```
  响应 `success=true`，并能解析出开始节点 PASS 动作、审批节点 id、审批节点 PASS 动作。
- **创建流程记录。** 运行：
  ```bash
  $FV capture start-create POST "/api/cmd/record/create?operatorId=$ADMIN_ID" "{\"workCode\":\"identity-demo\",\"formData\":{\"subject\":\"verify-start\",\"remark\":\"verification\"},\"actionId\":\"$START_ACTION_ID\",\"operatorSelectOperators\":{\"$APPROVAL_NODE_ID\":[{\"operatorId\":$U1,\"identity\":\"\"}]}}"
  START_RECORD_ID=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["data"])' "$E/start-create.response.json")
  ```
  响应 `success=true`，`data` 是开始节点记录 id（数字）。
- **查看开始节点详情。** 运行 `$FV capture start-detail GET "/api/cmd/record/detail?id=$START_RECORD_ID&operatorId=$ADMIN_ID"`。响应 `data.nodeType=START`，`data.actions` 同时包含 `PASS` 与 `SAVE`。
- **提交开始节点。** 运行：
  ```bash
  $FV capture start-submit POST "/api/cmd/record/action?operatorId=$ADMIN_ID" "{\"recordId\":$START_RECORD_ID,\"formData\":{\"subject\":\"verify-start\",\"remark\":\"verification\"},\"advice\":{\"actionId\":\"$START_ACTION_ID\"}}"
  ```
  响应 `success=true`。随后查询 user1 待办：
  ```bash
  $FV capture start-todo-after GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  APPROVAL_RECORD_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(max(x["recordId"] for x in d["list"]))' "$E/start-todo-after.response.json")
  ```
  待办列表出现新记录（全新库上为列表最大 `recordId`），`nodeType=APPROVAL`。
- **查看审批详情。** 运行 `$FV capture start-approval-detail GET "/api/cmd/record/detail?id=$APPROVAL_RECORD_ID&operatorId=$U1"`。响应 `data.nodeType=APPROVAL`，`data.todos[0].data.subject=verify-start`，`data.actions` 包含 `PASS`、`REJECT`、`SAVE`、`ADD_AUDIT`、`TRANSFER`、`RETURN`、`DELEGATE`。
- **审批通过。** 运行：
  ```bash
  $FV capture start-approve POST "/api/cmd/record/action?operatorId=$U1" "{\"recordId\":$APPROVAL_RECORD_ID,\"formData\":{\"subject\":\"verify-start\",\"remark\":\"verification\"},\"advice\":{\"actionId\":\"$APPROVAL_PASS_ACTION_ID\",\"advice\":\"同意\"}}"
  ```
  响应 `success=true`。
- **验证状态变化。** 查询 user1 已办与待办：
  ```bash
  $FV capture start-done-after GET "/api/query/record/done?operatorId=$U1&current=1&pageSize=100"
  $FV capture start-todo-done GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  ```
  `start-done-after.response.json` 的 `data.list` 包含 `recordId=$APPROVAL_RECORD_ID`，该条 `recordState=1`、`flowState=2`；`start-todo-done.response.json` 中不再包含该记录。
- **证据。** `start-*.request.txt`、`start-*.response.json`、`start-*.meta.txt` 位于 `$E`。

## Gotchas

- 节点与动作 id 每次全新启动随机生成，不能复用上一次启动或文档示例中的 id；必须从 `/api/cmd/workflow/load` 读取。
- 发起时 `actionId` 只按 id 在开始节点动作中查找（`FlowCreateService` 调用 `getActionById`），并不限于 PASS；实测传开始节点的 SAVE 动作也能成功创建记录。驱动与断言仍使用开始节点 PASS 动作。`operatorSelectOperators` 的 key 是审批节点 id，每项为 `{"operatorId":<id>,"identity":""}`（空串表示默认身份）；只传 `operatorSelectMap` 只表达人员 id 默认身份。
- `create` 只创建开始节点记录，不产生审批待办；必须再调用 `/api/cmd/record/action` 提交开始节点后，审批人的待办才出现。
- `action` 请求体必须带非空 `formData` 与 `advice.actionId`，否则返回 `validation.field.required`。
- 审批详情中的 `actions` 不是直接列出节点配置的全部动作：先经 `ActionManager.filterActions` 按 `enable` 与动作 `show(flowSession)` 过滤，再由 `FlowContent.filterUnsupportedActions` 隐藏无可用退回节点的 `RETURN`。例如种子流程审批节点配置了 8 个动作（含减签 `REDUCE_AUDIT`），但单审批人时 `ReduceAuditAction.show` 为 false，详情只返回 `PASS`、`REJECT`、`SAVE`、`ADD_AUDIT`、`TRANSFER`、`RETURN`、`DELEGATE`；`actionList` 保留节点配置的全部动作。
- 审批通过后流程结束（`flowState=2`），记录进入已办（`recordState=1`），待办列表不再包含该记录；只看动作返回 `success=true` 不足以证明完成。
- 新待办 `recordId` 在全新库上取列表最大值；若同一运行内已创建过更多记录，按“动作后待办列表与动作前列表的差集”定位新记录。