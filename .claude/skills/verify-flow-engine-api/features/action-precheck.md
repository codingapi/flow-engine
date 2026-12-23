# 动作预检

审批人在真正提交动作前可以调用只读预检接口，了解本次提交是否需要人工选择分支节点或为下游审批人设定操作人；
预检不落库、不推进流程、不产生待办/已办变化，输入非法时返回校验错误信封。

## Sub-features

- `precheck-approval` 对审批待办执行通过动作预检，返回该记录的确认需求。
- `precheck-start` 对开始节点记录执行通过动作预检，返回该记录的确认需求。
- `precheck-readonly` 预检前后待办列表与记录状态完全不变。
- `precheck-validation` 空 `records` 等非法输入返回校验错误，不抛 500。

## How to get to it (user POV)

- 动作预检：`POST /api/cmd/record/precheck?operatorId=<操作人id>`
- 读取待办：`GET /api/query/record/todo?operatorId=<操作人id>&current=1&pageSize=100`
- 读取详情：`GET /api/cmd/record/detail?id=<recordId>&operatorId=<操作人id>`
- 读取流程动作 id：`GET /api/cmd/workflow/load?id=<workflowId>`

## Driving it with flow-verify

Preconditions:

- 已执行 `$FV launch` 且 `$FV doctor` 返回 `DOCTOR OK`。
- 已执行 `$FV login admin admin`；定义 `FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh` 与 `E=$($FV evidence-dir)`。
- `user1` 至少有一条审批节点待办（全新库有 2 条；若之前步骤已全部办理，请重新 launch 全新实例）。

- **准备 id 与流程动作。**
  ```bash
  U1=$($FV user-id user1); ADMIN_ID=$($FV user-id admin); WID=$($FV workflow-id identity-demo)
  $FV capture precheck-wf-load GET "/api/cmd/workflow/load?id=$WID"
  START_ACTION_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; n=next(n for n in d["nodes"] if n["type"]=="START"); print(next(a["id"] for a in n["actions"] if a["type"]=="PASS"))' "$E/precheck-wf-load.response.json")
  APPROVAL_NODE_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(next(n["id"] for n in d["nodes"] if n["type"]=="APPROVAL"))' "$E/precheck-wf-load.response.json")
  APPROVAL_PASS_ACTION_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; n=next(n for n in d["nodes"] if n["type"]=="APPROVAL"); print(next(a["id"] for a in n["actions"] if a["type"]=="PASS"))' "$E/precheck-wf-load.response.json")
  ```
- **选取一条审批待办并读取表单数据。**
  ```bash
  $FV capture precheck-todo GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  RECORD_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(next(x["recordId"] for x in d["list"] if x["nodeId"]==sys.argv[2]))' "$E/precheck-todo.response.json" "$APPROVAL_NODE_ID")
  $FV capture precheck-detail GET "/api/cmd/record/detail?id=$RECORD_ID&operatorId=$U1"
  python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(json.dumps({"subject":d["todos"][0]["data"].get("subject"),"remark":d["todos"][0]["data"].get("remark")},ensure_ascii=False))' "$E/precheck-detail.response.json" > "$E/precheck-formdata.json"
  python3 -c 'import json,sys; fd=json.load(open(sys.argv[1])); rec=int(sys.argv[2]); action=sys.argv[3]; json.dump({"records":[{"recordId":rec,"formData":fd,"advice":{"actionId":action}}]},open(sys.argv[4],"w"),ensure_ascii=False)' "$E/precheck-formdata.json" "$RECORD_ID" "$APPROVAL_PASS_ACTION_ID" "$E/precheck-request.json"
  ```
  待办列表含审批记录；详情 `todos[0].data` 能取出 `subject` 与 `remark`。
- **审批节点动作预检。**
  ```bash
  $FV capture precheck-approval POST "/api/cmd/record/precheck?operatorId=$U1" "@$E/precheck-request.json"
  ```
  响应 `success=true`，`data.total=1`，`data.list[0].recordId=$RECORD_ID`，`manualNodeSelectRequired=false`，`confirmationUndetermined=false`，`options=[]`（种子流程下一节点是结束节点，无需下游选人）。
- **证明预检只读。**
  ```bash
  $FV capture precheck-todo-after GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  $FV capture precheck-detail-after GET "/api/cmd/record/detail?id=$RECORD_ID&operatorId=$U1"
  ```
  比对 `precheck-todo.response.json` 与 `precheck-todo-after.response.json`：待办 `recordId` 列表完全一致；`precheck-detail-after.response.json` 中该记录仍为 `recordState=0`、`flowState=0`。
- **开始节点动作预检。**
  ```bash
  $FV capture precheck-create POST "/api/cmd/record/create?operatorId=$ADMIN_ID" "{\"workCode\":\"identity-demo\",\"formData\":{\"subject\":\"precheck-start\",\"remark\":\"verification\"},\"actionId\":\"$START_ACTION_ID\",\"operatorSelectOperators\":{\"$APPROVAL_NODE_ID\":[{\"operatorId\":$U1,\"identity\":\"\"}]}}"
  START_RECORD_ID=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["data"])' "$E/precheck-create.response.json")
  $FV capture precheck-start POST "/api/cmd/record/precheck?operatorId=$ADMIN_ID" "{\"records\":[{\"recordId\":$START_RECORD_ID,\"formData\":{\"subject\":\"precheck-start\",\"remark\":\"verification\"},\"advice\":{\"actionId\":\"$START_ACTION_ID\"}}]}"
  ```
  开始节点预检响应 `success=true`，`data.list[0].recordId=$START_RECORD_ID`，`manualNodeSelectRequired=false`，`confirmationUndetermined=false`，`options=[]`；开始节点记录不会因此被提交，也不会产生新的审批待办。
- **校验错误信封。**
  ```bash
  $FV capture precheck-invalid POST "/api/cmd/record/precheck?operatorId=$U1" '{"records":[]}'
  ```
  响应 HTTP 状态记录在 `precheck-invalid.meta.txt`（200），响应体 `success=false`、`errCode=validation.field.required`、`errMessage` 包含 `records cannot be empty`。
- **证据。** `precheck-*.request.txt`、`precheck-*.response.json`、`precheck-*.meta.txt` 位于 `$E`。

## Gotchas

- 预检验证口径要求 `records` 非空、每项有 `recordId`/`formData`/`advice.actionId`；不满足时是 HTTP 200 + `success=false` 的校验错误信封，不是 HTTP 500。
- `advice.operatorId` 会被控制器用请求的 `operatorId` 覆盖；调用时必须传 `operatorId` 查询参数以指定操作人身份上下文。
- 预检不接收 `operatorSelectMap` / `operatorSelectOperators`；它只回答“需要为哪些下游节点选人”，不保存本次选择。
- 预检只读：不要用预检代替真实 `/api/cmd/record/action` 提交；证明必须包含预检前后待办与记录状态不变。
- `formData` 应取记录实际表单数据（详情 `todos[0].data`），否则可能因表单校验缺失字段失败。
- 开始节点预检不会提交开始节点；需要观察审批待办仍只在真实提交后出现。