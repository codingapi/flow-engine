---
name: verify-flow-engine-api
description: "验证 Flow Engine 示例应用（flow-engine-example）的 REST API 行为：启动隔离实例、只读体检、驱动工作流/审批/查询/Mock 沙箱接口并捕获证据。当需要端到端验证 flow-engine 的 API 行为、复现流程问题或采集接口证据时使用。"
---

# 验证 Flow Engine API

本技能只覆盖 REST API 面，驱动真实运行的 `flow-engine-example`（Spring Boot 3.5.9，端口动态分配），
通过 REST API（`/user/login`、`/api/cmd/**`、`/api/query/**`）走用户路径并保存证据。
浏览器 UI 验证由同目录区域的 `verify-flow-engine` 技能（`control-flow-engine` + 无头 Chrome）负责，两者互不替代。
所有命令默认在仓库根目录执行，并统一定义：

```bash
FV=.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh
```

先读 [features/README.md](./features/README.md) 的能力地图，再按对应 feature 文件驱动。
本技能不做产品代码修改，不触碰仓库根目录的 `./example.db`。

## Launch

```bash
$FV launch
```

启动助手会：

- 选择空闲端口（`FLOW_VERIFY_PORT` 可指定，默认由 Python 绑定 0 端口取得），
  在 `/tmp/flow-engine-verify/run-<RUN_ID>/` 下以临时工作目录启动示例应用；
- 使用隔离 H2：`--spring.datasource.url=jdbc:h2:file:/tmp/flow-engine-verify/run-<RUN_ID>/example.db`，
  日志、H2 文件、token 全部留在该临时目录，不会写入仓库 `./example.db`；
- 如果 `flow-engine-example/target/flow-engine-example-*.jar` 不存在，则先离线构建：
  `./mvnw -o -q -pl flow-engine-example -am package -DskipTests`
  （`FLOW_VERIFY_REBUILD=1` 可强制重建，`FLOW_VERIFY_JAR` 可指定 jar）；
- 就绪判定不是只看端口：先等日志出现 `Started ServerApplication`，再确认
  `admin/admin` 登录成功、种子流程 `identity-demo` 可查询、种子账号 `admin/user1/user2` 均存在。
  种子数据由 `ApplicationRunner` 写入，可能晚于 `Started` 日志；未完成前不算可用；
- 成功后输出 `RUN_ID`、`BASE_URL`、`PORT`、`PID`、`LOG_FILE`、`EVIDENCE_DIR`，
  状态写入 `/tmp/flow-engine-verify/run-<RUN_ID>/state.env`，当前运行指针写入
  `/tmp/flow-engine-verify/current`；并自动以 `admin/admin` 登录，写入默认 token。

事实基线（全新临时库）：

- 认证：`POST /user/login`，JSON `{"username":"...","password":"..."}`，返回
  `data.token`；后续请求头为原始 token：`Authorization: <token>`（**不加** `Bearer `）。
- 账号：`admin/admin`（流程管理员，id=1）、`user1/123456`（张三，id=2）、
  `user2/123456`（李四，id=3）。id 建议通过 `$FV user-id <account>` 动态获取。
- 种子流程：编码 `identity-demo`，结构 `START -> APPROVAL（发起人指定审批人）-> END`，
  初始化时已产生 3 条流程实例：user1 默认身份待办、user1 `department1` 待办、user2 `department2` 待办。
- 节点/动作 id 每次全新启动都会重新生成，禁止硬编码，必须从 `/api/cmd/workflow/load` 读取。

同一时间只允许一个当前验证实例：若当前 PID 仍存活，`launch` 会拒绝再次启动并提示先执行 cleanup。
**不要**驱动不是本次验证启动的实例（例如已存在的 8090 或 18090 端口进程）。

## Doctor

```bash
$FV doctor
```

只读体检，回答“这个实例值不值得驱动”：

- 记录的 PID 存活；
- 端口监听者包含记录的 PID（`lsof -nP -iTCP:<PORT> -sTCP:LISTEN -t`）；
- 进程命令包含 `flow-engine-example` 且带 `--server.port=<PORT>`；
- 当前 jar 的 sha256 与启动时记录一致（防止运行的是旧包/被替换的包）；
- 日志包含启动标记 `Started ServerApplication`；
- `admin/admin` 登录成功；
- 种子流程 `identity-demo` 存在；
- 种子账号 `admin/user1/user2` 都存在。

全部通过时以 0 退出并打印 `DOCTOR OK ...`；任一失败打印 `FAIL ...` 并以非 0 退出。
体检失败时先 `$FV cleanup` 再重新 `$FV launch`，不要继续驱动异常实例。

## Drive

助手命令（详见 [Helpers](#helpers)）：

- `$FV login <user> <pass>`：登录并保存 token（同时成为默认 actor）；
- `$FV api <METHOD> <PATH> [JSON_BODY|@file]`：带 `Authorization` 发送请求；
  `VERIFY_ACTOR=<user>` 可临时切换到该用户已保存的 token；
- `$FV capture <name> <METHOD> <PATH> [JSON_BODY|@file]`：发送请求并把请求、响应、响应头、
  HTTP 状态写入证据目录（标准输出仍是响应体，便于管道解析）。
- 请求参数约定：
  - `operatorId=<id>` 覆盖当前操作人（便于用 admin token 驱动其他用户），
    控制器在覆盖 `operatorId` 时会把身份视为默认身份，除非显式传 `X-Operator-Identity`；
  - `FLOW_VERIFY_IDENTITY=<identity>` 环境变量会附加 `X-Operator-Identity` 请求头；
  - `mockKey=<key>` 把 `/api/cmd/record/**` 与 `/api/query/record/**` 切到 Mock 沙箱。
- 响应统一是框架信封：成功 `{"success":true,...,"data":...}`；业务失败通常仍是 HTTP 200，
  但 `success=false` 且带 `errCode`/`errMessage`，断言时必须检查信封字段，不能只看 HTTP 状态。

最小冒烟（同时可证明登录与查询链路）：

```bash
$FV login admin admin
$FV capture smoke-workflows GET '/api/query/workflow/list?current=1&pageSize=20'
```

完整行为按能力地图逐项驱动，每个 feature 文件给出字面命令与可观察结果。

## Evidence

默认证据目录：`.claude/skills/verify-flow-engine-api/evidence/<RUN_ID>/`
（可用 `FLOW_VERIFY_EVIDENCE_DIR` 覆盖；`$FV evidence-dir` 打印当前路径）。
证据目录与 `/tmp` 临时运行目录分离，cleanup 不会删除它。

- `$FV capture <name> ...` 生成：
  - `<name>.request.txt`：时间、method、path、actor/identity、请求体（`@file` 时记录引用路径）；
  - `<name>.response.json`：原始响应体；
  - `<name>.headers.txt`：响应头（导出接口可看到 `Content-Disposition`）；
  - `<name>.meta.txt`：`http_status`、响应/响应头文件路径。
- `$FV snapshot <name>` 把标准输入保存为 `$EVIDENCE_DIR/<name>`，用于保存中间断言或摘要。

证明标准：

- 走真实用户 HTTP 路径，不用内部 setter 或测试专用接口；
- 同时记录“动作请求”和“动作后的可观察状态”，例如发起/审批动作之后必须再用查询或详情接口
  看到待办迁移、已办出现或记录状态变化，而不是只看动作返回 `success=true`；
- 对写操作验证副作用：查询列表、详情字段、状态值（`recordState`/`flowState`）与请求前对比；
- 仅以 `success`、`errCode`、`data` 的实际值断言；失败就是失败，不能跳过步骤或放宽断言；
- 记录 feature id、入口和所用命令；某入口被前置条件/路由阻断时，按原命令记录失败原因，
  不得用另一条便利路径冒充已通过；
- cleanup 结束后确保证据文件仍然存在。

## Cleanup

```bash
$FV cleanup
```

清理行为：

- 只停止本次启动记录的 PID，并且在 kill 前校验该 PID 的命令行包含 `flow-engine-example`，
  绝不按进程名批量杀进程，也不会杀占用同端口的其他进程；
- 删除临时运行目录 `/tmp/flow-engine-verify/run-<RUN_ID>/`（含 `example.db`、日志、token、
  `state.env`）；`FLOW_VERIFY_KEEP_RUN_DIR=1` 可保留供排查；
- 移除当前运行指针 `/tmp/flow-engine-verify/current`；
- **保留**证据目录并列出其中的所有文件。

清理后确认证据仍在：

```bash
ls -R .claude/skills/verify-flow-engine-api/evidence/<RUN_ID>
```

每次失败的驱动尝试后也要执行 cleanup，避免残留进程和端口；不要用 `rm -rf` 清理证据目录。

## Helpers

唯一助手脚本（已可执行）：
`.claude/skills/verify-flow-engine-api/scripts/flow-verify.sh`

```bash
$FV launch                                  # 启动隔离实例并等待种子数据可用
$FV doctor                                  # 只读体检（进程/端口归属/jar sha/启动标记/登录/种子）
$FV login <username> <password>             # 登录并保存 token（写入 token.<user> 与当前 token）
$FV api <METHOD> <PATH> [BODY|@file]        # 发送带认证头的请求，输出响应体
$FV capture <name> <METHOD> <PATH> [BODY]   # 发送请求并保存 request/response/headers/meta 证据
$FV snapshot <name>                         # 从 stdin 保存快照到证据目录
$FV evidence-dir                            # 打印当前证据目录
$FV user-id <account>                       # 通过 admin token 解析种子账号数字 id
$FV workflow-id <code>                      # 通过 admin token 解析流程编码对应流程 id
$FV cleanup                                 # 停止本次 PID、删除临时运行目录、保留证据
```

可用环境变量：

- `FLOW_VERIFY_PORT`：指定端口（默认自动挑选空闲端口）；
- `FLOW_VERIFY_RUN_ID`：指定本次运行 id（默认时间戳-进程号）；
- `FLOW_VERIFY_STATE_ROOT`：状态/临时运行根目录（默认 `/tmp/flow-engine-verify`）；
- `FLOW_VERIFY_EVIDENCE_DIR`：证据目录（默认技能目录下 `evidence/<RUN_ID>`）；
- `FLOW_VERIFY_JAR` / `FLOW_VERIFY_REBUILD=1`：指定 jar 或启动前强制离线重建；
- `FLOW_VERIFY_TIMEOUT`：等待就绪秒数（默认 90）；
- `VERIFY_ACTOR`：`api`/`capture` 使用的 actor token（默认最近一次登录用户）；
- `FLOW_VERIFY_IDENTITY`：附加 `X-Operator-Identity` 请求头；
- `FLOW_VERIFY_KEEP_RUN_DIR=1`：cleanup 时保留临时运行目录。