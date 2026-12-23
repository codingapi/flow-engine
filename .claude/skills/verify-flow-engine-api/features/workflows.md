# 工作流保存、加载与导入导出

流程管理员可以列出和加载流程设计，修改标题保存并回读；可以把流程导出为可迁移 JSON，
再把该导出内容以 Base64 形式导入生成一条新流程（源编码已存在时生成新的随机流程编码），并查询流程编码是否存在。

## Sub-features

- `workflow-list` 列出全部流程，能看到种子流程 `identity-demo`。
- `workflow-load` 按流程 id 加载完整设计 JSON，包含 `START/APPROVAL/END` 节点。
- `workflow-save` 修改流程标题后保存，并通过再次加载确认生效。
- `workflow-export` 导出带 `format/schemaVersion/workflow/versions/groovyScripts` 的迁移 JSON，并带下载文件名。
- `workflow-import` 以 Base64 内容导入导出 JSON，生成新的流程 id；源编码不存在时保留原编码，已存在时生成随机流程编码。
- `workflow-exists` 按流程编码查询存在性，存在为 `true`，不存在为 `false`。

## How to get to it (user POV)

- 流程列表：`GET /api/query/workflow/list?current=1&pageSize=20`
- 加载设计：`GET /api/cmd/workflow/load?id=<workflowId>`
- 保存设计：`POST /api/cmd/workflow/save`，请求体为设计 JSON
- 导出流程：`GET /api/cmd/workflow/export?id=<workflowId>`
- 导入流程：`POST /api/cmd/workflow/import`，请求体 `{"file":"<Base64 或 data URL>","mode":"INCREMENTAL"}`
- 查询编码存在性：`GET /api/cmd/workflow/exists?code=<code>`

## Driving it with flow-verify

Preconditions:

- 已执行 `$FV launch` 且 `$FV doctor` 返回 `DOCTOR OK`。
- 已执行 `$FV login admin admin`；定义 `FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh` 与 `E=$($FV evidence-dir)`。
- 使用本次启动的临时库；保存步骤会短暂改名种子流程，步骤末尾会改回原标题。

- **列出流程。** 运行 `$FV capture wf-list GET '/api/query/workflow/list?current=1&pageSize=20'`。响应 `success=true`，`data.list` 中存在 `code=identity-demo`；取流程 id：`WID=$($FV workflow-id identity-demo)`。
- **加载设计。** 运行 `$FV capture wf-load GET "/api/cmd/workflow/load?id=$WID"`。响应 `data.id` 等于 `WID`，`data.code=identity-demo`，`data.nodes` 含 `START`、`APPROVAL`、`END`。
- **修改标题保存。** 从加载响应生成改名请求体并保存：
  ```bash
  python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; d["title"]="身份标识验证流程-验证改名"; json.dump(d,open(sys.argv[2],"w"),ensure_ascii=False)' "$E/wf-load.response.json" "$E/wf-save-request.json"
  $FV capture wf-save POST '/api/cmd/workflow/save' "@$E/wf-save-request.json"
  $FV capture wf-reload GET "/api/cmd/workflow/load?id=$WID"
  ```
  保存响应 `success=true` 且 `data.title` 为改名后的值；`wf-reload` 的 `data.title` 同样是 `身份标识验证流程-验证改名`。
- **恢复种子标题。** 用最初加载的响应重新保存：
  ```bash
  python3 -c 'import json,sys; d=json.load(open(sys.argv[1]))["data"]; json.dump(d,open(sys.argv[2],"w"),ensure_ascii=False)' "$E/wf-load.response.json" "$E/wf-restore-request.json"
  $FV capture wf-restore POST '/api/cmd/workflow/save' "@$E/wf-restore-request.json"
  ```
  响应 `success=true`，再次加载标题恢复为 `身份标识验证流程`。
- **导出流程。** 运行 `$FV capture wf-export GET "/api/cmd/workflow/export?id=$WID"`。响应体是裸导出 JSON（不是 `{success,data}` 信封），包含 `format=flow-engine-workflow`、`schemaVersion=1`、`workflow.code=identity-demo`、非空 `versions` 与 `groovyScripts`；`wf-export.headers.txt` 含 `Content-Disposition: attachment;filename=workflow_<id>.json`。
- **导入流程。** 把导出文件 Base64 编码后导入：
  ```bash
  python3 -c 'import base64,json,sys; raw=open(sys.argv[1],"rb").read(); json.dump({"file":base64.b64encode(raw).decode(),"mode":"INCREMENTAL"},open(sys.argv[2],"w"))' "$E/wf-export.response.json" "$E/wf-import-request.json"
  $FV capture wf-import POST '/api/cmd/workflow/import' "@$E/wf-import-request.json"
  NEWID=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["data"])' "$E/wf-import.response.json")
  $FV capture wf-imported-load GET "/api/cmd/workflow/load?id=$NEWID"
  ```
  响应 `success=true`，`data` 是新流程 id（赋值给 `NEWID`）；再加载该 id 可见相同节点结构、标题，以及因源编码 `identity-demo` 已存在而重新生成的流程编码（不是 `identity-demo`）。
- **查询编码存在性。** 运行 `$FV capture wf-exists GET '/api/cmd/workflow/exists?code=identity-demo'` 得到 `data=true`；运行 `$FV capture wf-exists-missing GET '/api/cmd/workflow/exists?code=verify-missing'` 得到 `data=false`。
- **证据。** 上述 `capture` 生成的 `wf-*.request.txt`、`wf-*.response.json`、`wf-*.headers.txt`、`wf-*.meta.txt` 均位于 `$E`。

## Gotchas

- 导入接口的 `file` 字段必须是导出 JSON 的 Base64（可带 data URL 前缀）。直接传原始 JSON 文本会返回 `system.err` 与 `Invalid Base64 string: ...`。
- 导出响应是裸 JSON 文件内容，不是框架信封；不要按 `data.xxx` 解析导出结果。
- `POST /api/cmd/workflow/create` 返回的默认设计 JSON 缺少表单等完整字段，直接 `POST /api/cmd/workflow/save` 会返回 `success=false`、`errCode=system.err`、`errMessage=Cannot parse null string`。保存验证应从 `/api/cmd/workflow/load` 取得完整设计，或使用真实前端保存的完整载荷。
- `INCREMENTAL` 导入的编码规则：源编码不存在时保留原编码；遇到已存在的流程编码时保留内容并生成新的随机流程编码，两种情况都会生成新流程 id。不要断言导入后仍为 `identity-demo`（种子流程编码已存在）。
- 认证头是原始 JWT，不要加 `Bearer ` 前缀。
- 保存会改写种子流程标题；每个 feature 默认使用全新临时库，若在同一运行内连续驱动，必须执行“恢复种子标题”步骤。