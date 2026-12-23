# Flow Engine 验证能力地图

本目录维护 Flow Engine 示例应用（`flow-engine-example`）用户可见行为的验证配方。
驱动前先读本索引，再按对应 feature 文件执行。每个 feature 文件固定使用四个二级章节：
`Sub-features`、`How to get to it (user POV)`、`Driving it with flow-verify`、`Gotchas`。

## 基线前提

- 在仓库根目录执行命令，并定义助手路径：`FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh`。
- 每次验证使用 `$FV launch` 启动的隔离实例：临时 H2 位于 `/tmp/flow-engine-verify/run-<RUN_ID>/example.db`，
  不得写入仓库根目录的 `./example.db`，也不得驱动不是本次启动的实例。
- 种子数据（全新临时库）：账号 `admin/admin`（流程管理员，id=1）、`user1/123456`
  （张三，id=2）、`user2/123456`（李四，id=3）；流程 `identity-demo` 为
  `START -> APPROVAL（发起人指定审批人）-> END`，已有 3 条运行中实例：
  user1 默认身份待办 1 条、user1 `department1` 待办 1 条、user2 `department2` 待办 1 条。
  用户 id 用 `$FV user-id <account>` 获取，流程 id 用 `$FV workflow-id identity-demo` 获取；
  节点和动作 id 每次启动随机生成，必须从流程加载接口读取。
- 驱动前先运行 `$FV doctor`，只有 `DOCTOR OK` 才继续。
- 每个 feature 文件默认从基线状态开始；会写数据的 feature 在临时库中留下状态是允许的，
  但必须在独立临时库运行，或按文件中给出的前后差值和恢复步骤断言。

## 驱动约定

- 认证：`POST /user/login` 换取 token，请求头使用原始 token：`Authorization: <token>`（无 `Bearer `）。
  `$FV login <user> <pass>` 保存 token 并成为默认 actor；`VERIFY_ACTOR=<user>` 可切换已登录用户。
- 身份与操作人：`operatorId=<id>` 查询参数覆盖当前操作人；`FLOW_VERIFY_IDENTITY=<identity>`
  环境变量附加 `X-Operator-Identity` 请求头。
- 沙箱：`mockKey=<key>` 是 `/api/cmd/record/**` 与 `/api/query/record/**` 的沙箱开关。
- 响应是框架信封：`{"success":...,"errCode":...,"errMessage":...,"data":...}`；
  业务错误通常是 HTTP 200 但 `success=false`，必须断言信封字段。
- 证据统一用 `$FV capture <name> <METHOD> <PATH> [BODY|@file]` 捕获，写入
  `.claude/skills/verify-flow-engine-api/evidence/<RUN_ID>/`；`$FV evidence-dir` 给出当前路径。

## 证明与跳过报告

- 证明必须包含动作请求和动作后的第二视角状态（查询列表、详情或状态字段），不要只断言动作返回成功。
- 断言实际响应字段与状态值，例如 `recordState=1`、`flowState=2`、`errCode`、`total` 变化。
- 每个 feature 记录使用的 feature id 与入口路径。
- 任何入口若被前置条件或路由阻断，记录原命令、失败输出与未满足的前置条件；
  不得用另一个便利入口冒充该入口已验证，也不得编造结果。
- 清理只删除临时运行目录和进程，证据文件必须保留在证据目录中。

## Features

- [工作流保存、加载与导入导出](./workflows.md) — 列表/加载种子流程、修改标题保存回读、导出可迁移 JSON、Base64 导入（编码冲突时生成新编码）、存在性查询。
- [发起与审批动作](./start-and-approval.md) — 发起流程、提交开始节点生成审批待办、查看审批详情、审批通过并完成流程。
- [动作预检](./action-precheck.md) — 只读预检开始/审批动作、确认不落库不推进、校验错误信封。
- [待办与已办查询](./todo-done-query.md) — 待办/已办/全量/抄送列表、身份锁定查询、办理后待办迁移到已办。
- [Mock 沙箱隔离](./mock-sandbox.md) — 创建沙箱、沙箱内发起审批、真实数据不变、清理后 key 明确失效。