# 待办与已办查询

流程参与人可以查询自己的待办、已办和抄送列表，流程管理员可查询全量流程记录；
办理动作完成后，记录从待办迁移到已办并带出完成状态；按身份锁定查询时只返回指定身份的记录。

## Sub-features

- `query-todo` 查询用户待办，默认返回该用户全部身份的待办。
- `query-todo-locked` 传 `identityScope=LOCKED` 时只返回当前身份（含 `X-Operator-Identity`）的待办。
- `query-done` 查询用户已办，办理通过后出现对应记录且 `recordState=1`、`flowState=2`。
- `query-notify` 查询用户抄送记录，种子基线下为空列表且 `success=true`。
- `query-list` 查询全量流程记录列表。
- `query-transition` 办理一条待办后，待办总数减 1、已办总数加 1。

## How to get to it (user POV)

- 待办：`GET /api/query/record/todo?operatorId=<id>&current=1&pageSize=100`
- 全部身份待办/已办默认不按身份过滤；锁定当前身份加 `identityScope=LOCKED`；
  指定身份同时加请求头 `X-Operator-Identity: <identity>`（助手使用 `FLOW_VERIFY_IDENTITY`）。
- 已办：`GET /api/query/record/done?operatorId=<id>&current=1&pageSize=100`
- 抄送：`GET /api/query/record/notify?operatorId=<id>&current=1&pageSize=20`
- 全量：`GET /api/query/record/list?current=1&pageSize=100`
- 办理动作：`POST /api/cmd/record/action?operatorId=<id>`

## Driving it with flow-verify

Preconditions:

- 已执行 `$FV launch` 且 `$FV doctor` 返回 `DOCTOR OK`。
- 已执行 `$FV login admin admin`；定义 `FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh` 与 `E=$($FV evidence-dir)`。
- `user1` 至少有一条审批待办（全新库为 2 条：默认身份 1 条、`department1` 1 条；全新库已办为 0）。
- 本 feature 会办理一条待办；建议在全新临时库运行，或按前后差值断言。

- **准备流程 id 与动作 id。**
  ```bash
  U1=$($FV user-id user1); WID=$($FV workflow-id identity-demo)
  $FV capture query-wf-load GET "/api/cmd/workflow/load?id=$WID"
  APPROVAL_NODE_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(next(n["id"] for n in d["nodes"] if n["type"]=="APPROVAL"))' "$E/query-wf-load.response.json")
  APPROVAL_PASS_ACTION_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; n=next(n for n in d["nodes"] if n["type"]=="APPROVAL"); print(next(a["id"] for a in n["actions"] if a["type"]=="PASS"))' "$E/query-wf-load.response.json")
  ```
- **查询待办与已办基线。**
  ```bash
  $FV capture query-todo-before GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  $FV capture query-done-before GET "/api/query/record/done?operatorId=$U1&current=1&pageSize=100"
  ```
  全新库：待办 `data.total=2`（`list` 中同时有 `currentOperatorIdentity` 为空串与 `department1` 的记录），已办 `data.total=0`，两者 `success=true`。
- **查询抄送与全量。**
  ```bash
  $FV capture query-notify GET "/api/query/record/notify?operatorId=$U1&current=1&pageSize=20"
  $FV capture query-all GET "/api/query/record/list?current=1&pageSize=100"
  ```
  抄送 `success=true`、种子基线下 `data.total=0`；全量 `success=true` 且 `data.total` 至少包含待办与已办记录数。
- **身份锁定查询。**
  ```bash
  $FV capture query-todo-locked-default GET "/api/query/record/todo?operatorId=$U1&identityScope=LOCKED&current=1&pageSize=100"
  FLOW_VERIFY_IDENTITY=department1 $FV capture query-todo-locked-dept1 GET "/api/query/record/todo?operatorId=$U1&identityScope=LOCKED&current=1&pageSize=100"
  ```
  全新库：默认身份锁定返回 1 条且 `currentOperatorIdentity=""`；`department1` 锁定返回 1 条且 `currentOperatorIdentity="department1"`；两者 `success=true`。若前置步骤已办理过其中一条，仍应满足“返回记录的 `currentOperatorIdentity` 全部等于请求身份”。
- **办理一条待办。**
  ```bash
  RECORD_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(next(x["recordId"] for x in d["list"] if x["nodeId"]==sys.argv[2]))' "$E/query-todo-before.response.json" "$APPROVAL_NODE_ID")
  $FV capture query-detail GET "/api/cmd/record/detail?id=$RECORD_ID&operatorId=$U1"
  python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(json.dumps({"subject":d["todos"][0]["data"].get("subject"),"remark":d["todos"][0]["data"].get("remark")},ensure_ascii=False))' "$E/query-detail.response.json" > "$E/query-formdata.json"
  FORM=$(cat "$E/query-formdata.json")
  $FV capture query-approve POST "/api/cmd/record/action?operatorId=$U1" "{\"recordId\":$RECORD_ID,\"formData\":$FORM,\"advice\":{\"actionId\":\"$APPROVAL_PASS_ACTION_ID\"}}"
  ```
  `query-approve` 响应 `success=true`。
- **验证待办迁移到已办。**
  ```bash
  $FV capture query-todo-after GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  $FV capture query-done-after GET "/api/query/record/done?operatorId=$U1&current=1&pageSize=100"
  ```
  对比前后：`query-todo-after.response.json` 的 `data.total` 比基线少 1，且 `$RECORD_ID` 不在待办列表；`query-done-after.response.json` 的 `data.total` 比基线多 1，且 `$RECORD_ID` 出现在已办列表，该条 `recordState=1`、`flowState=2`。
- **证据。** `query-*.request.txt`、`query-*.response.json`、`query-*.meta.txt` 位于 `$E`。

## Gotchas

- 查询接口默认返回该用户全部身份的待办/已办；只有显式传 `identityScope=LOCKED`（或 `lockIdentity=true`）才按身份过滤。`operatorIdentity` 或 `X-Operator-Identity` 本身不改变查询范围，只作为身份上下文。
- 传 `operatorId` 查询参数时，控制器把当前身份视为默认身份（空串），除非同时指定身份：查询参数 `operatorIdentity=department1` 或请求头 `X-Operator-Identity: department1` 均可。
- `identityScope`/`lockIdentity` 与身份参数放在查询参数或请求头均可（控制器优先读请求头，其次读同名查询参数）。`/api/query/record/*` 直接用 `PageRequest.of(current, pageSize)` 分页，不会把查询参数当实体过滤字段；`SearchRequest` 实体过滤异常只影响会做实体过滤的接口（如 `/api/query/workflow/list`），不要把 `operatorIdentity` 等身份参数传给那类接口。
- 已办基线为 0 只适用于全新临时库；在同一运行内连续驱动时，用前后差值和“记录是否出现在/消失于列表”断言。
- 办理通过后流程在种子流程中已完成：`flowState=2` 表示流程完成，`recordState=1` 表示该记录已办；只看待办减少不够，必须同时检查已办出现。
- 抄送 `notify` 在种子基线下为 0 条是正常结果，断言 `success=true` 与 `data.total=0`，不要误判为接口失败。