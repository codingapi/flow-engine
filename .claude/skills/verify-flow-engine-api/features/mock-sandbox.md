# Mock 沙箱隔离

流程管理员可以创建一个内存 Mock 沙箱，在沙箱内通过 `mockKey` 发起并办理流程；
沙箱记录与真实数据库完全隔离，清理沙箱后继续使用旧 `mockKey` 会明确失败而不是回落到真实数据。

## Sub-features

- `mock-create` 流程管理员创建 Mock 沙箱并得到 `mockKey`。
- `mock-isolated-write` 沙箱内创建流程并提交开始节点，沙箱待办出现新审批待办。
- `mock-real-unchanged` 沙箱操作前后，真实待办列表总数与记录 id 完全不变。
- `mock-clean` 调用清理接口删除沙箱。
- `mock-expired-key` 清理后带旧 `mockKey` 查询返回明确的 `mock.instance.notFound` 错误。

## How to get to it (user POV)

- 创建沙箱：`POST /api/cmd/workflow/mock`（需要流程管理员 token）
- 清理沙箱：`POST /api/cmd/workflow/cleanMock`，请求体 `{"id":"<mockKey>"}`
- 沙箱内记录操作：在 `/api/cmd/record/**` 请求上加查询参数 `mockKey=<key>`
- 沙箱内查询：在 `/api/query/record/**` 请求上加查询参数 `mockKey=<key>`

## Driving it with flow-verify

Preconditions:

- 已执行 `$FV launch` 且 `$FV doctor` 返回 `DOCTOR OK`。
- 默认 token 为流程管理员 `admin`（已执行 `$FV login admin admin`）；定义
  `FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh` 与 `E=$($FV evidence-dir)`。
- 种子流程 `identity-demo` 存在；`user1` 可以使用种子账号查询待办。

- **准备 id 与动作 id。**
  ```bash
  ADMIN_ID=$($FV user-id admin); U1=$($FV user-id user1); WID=$($FV workflow-id identity-demo)
  $FV capture mock-wf-load GET "/api/cmd/workflow/load?id=$WID"
  START_ACTION_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; n=next(n for n in d["nodes"] if n["type"]=="START"); print(next(a["id"] for a in n["actions"] if a["type"]=="PASS"))' "$E/mock-wf-load.response.json")
  APPROVAL_NODE_ID=$(python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; print(next(n["id"] for n in d["nodes"] if n["type"]=="APPROVAL"))' "$E/mock-wf-load.response.json")
  ```
- **记录真实待办基线。**
  ```bash
  $FV capture mock-real-before GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  ```
  响应 `success=true`，记下 `data.total` 与 `list[].recordId`。
- **创建沙箱。**
  ```bash
  $FV capture mock-create POST '/api/cmd/workflow/mock'
  MK=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["data"])' "$E/mock-create.response.json")
  ```
  响应 `success=true`，`data` 为非空 `mockKey`。
- **确认沙箱初始为空。**
  ```bash
  $FV capture mock-todo-before GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100&mockKey=$MK"
  ```
  响应 `success=true`、`data.total=0`、`data.list=[]`（沙箱记录仓储为全新内存实例）。
- **在沙箱内创建并提交开始节点。**
  ```bash
  $FV capture mock-record-create POST "/api/cmd/record/create?operatorId=$ADMIN_ID&mockKey=$MK" "{\"workCode\":\"identity-demo\",\"formData\":{\"subject\":\"mock-isolation\",\"remark\":\"verification\"},\"actionId\":\"$START_ACTION_ID\",\"operatorSelectOperators\":{\"$APPROVAL_NODE_ID\":[{\"operatorId\":$U1,\"identity\":\"\"}]}}"
  MRID=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["data"])' "$E/mock-record-create.response.json")
  $FV capture mock-record-action POST "/api/cmd/record/action?operatorId=$ADMIN_ID&mockKey=$MK" "{\"recordId\":$MRID,\"formData\":{\"subject\":\"mock-isolation\",\"remark\":\"verification\"},\"advice\":{\"actionId\":\"$START_ACTION_ID\"}}"
  ```
  `mock-record-create` 返回沙箱内记录 id（全新沙箱为 1），`mock-record-action` 响应 `success=true`。
- **观察沙箱待办。**
  ```bash
  $FV capture mock-todo-after GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100&mockKey=$MK"
  ```
  响应 `success=true`、`data.total=1`，唯一记录 `nodeType=APPROVAL`、`currentOperatorId=$U1`、`workCode=identity-demo`。
- **确认真实数据未受影响。**
  ```bash
  $FV capture mock-real-after GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100"
  ```
  `mock-real-after.response.json` 与 `mock-real-before.response.json` 的 `data.total` 相等，`list[].recordId` 顺序与集合完全一致，不包含沙箱新待办。
- **清理沙箱并用旧 key 验证失效。**
  ```bash
  $FV capture mock-clean POST '/api/cmd/workflow/cleanMock' "{\"id\":\"$MK\"}"
  $FV capture mock-expired GET "/api/query/record/todo?operatorId=$U1&current=1&pageSize=100&mockKey=$MK"
  ```
  `mock-clean` 响应 `success=true`；`mock-expired` 响应 `success=false`、`errCode=mock.instance.notFound`、`errMessage` 包含 `Mock sandbox instance not found or expired`，且 `mock-expired.meta.txt` 的 HTTP 状态为 200（业务错误信封）。
- **证据。** `mock-*.request.txt`、`mock-*.response.json`、`mock-*.meta.txt` 位于 `$E`。

## Gotchas

- 创建沙箱 `POST /api/cmd/workflow/mock` 只有流程管理员可用；非管理员 token 会返回权限错误。
- 沙箱开关 `mockKey` 只作用于记录命令与记录查询控制器（`/api/cmd/record/**`、`/api/query/record/**`）。
  流程定义控制器 `/api/cmd/workflow/**`（除 mock/cleanMock 本身）**不接收** `mockKey`，会直接读写真实流程定义；不要在沙箱隔离验证里通过 workflow 保存接口改流程。
- 沙箱记录仓储是内存实现，记录 id 与真实库无关（全新沙箱从 1 开始）；不要用真实库记录 id 断言沙箱数据。
- 沙箱与真实库共享流程定义读取和操作者网关，因此种子流程 `identity-demo` 与账号 `admin/user1/user2` 在沙箱内同样可用。
- 清理后旧 `mockKey` 必须返回 `mock.instance.notFound`（不回落到真实数据）；若返回真实待办说明 fail-fast 行为被破坏，应记录缺陷而不是放宽断言。
- `mockKey` 缓存只在应用进程内存中，重启应用后旧 key 均失效；每个验证运行重新创建沙箱。
- 在沙箱内也需按 `operatorId` 指定操作人；沙箱流程记录不会出现在真实待办/已办查询中。