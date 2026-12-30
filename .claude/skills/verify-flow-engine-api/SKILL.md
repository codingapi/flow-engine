---
name: verify-flow-engine-api
description: 在独立 H2 实例中验证 Flow Engine 示例应用的用户、流程定义、执行、查询、脚本与沙箱 HTTP 接口。适用于接口回归、功能地图核查和故障复现。
---

# 验证 Flow Engine API

> 模块为示例应用，范围为本机 HTTP 验证。前置见[接口集成说明](../../../docs/Integration/rest-api.md)。

按[功能地图](./features/README.md)选择全量或单页命令。浏览器入口由[PC 端技能](../verify-flow-engine/SKILL.md)驱动，HTTP 结果不能代替页面交互证据。

## Launch

在仓库根目录准备 Java 17、Maven、Python 3.9 或更高版本、Bash、curl、lsof、ps、shasum 或 sha256sum。已有当前代码构建的示例 JAR 时可直接运行功能页。单独构建后端使用以下命令。

```bash
mvn -B -pl flow-engine-example -am package -DskipTests
```

全量执行自动完成启动、体检、业务验证、清理与证据检查。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-all --feature all --port 19451
```

- 运行编号使用字母、数字、下划线和连字符，以字母或数字开头。重复执行须改用新编号。端口可省略，助手自动选择空闲端口。不同实例使用不同端口与临时目录。
- 使用 `flow-engine-example/target` 中的示例 JAR。启动时仅监听 `127.0.0.1`。H2、日志和登录凭据存放在本次独立临时目录。只操作本次启动的示例实例。
- 启动成功要求应用完成初始化、管理员登录有效、用户列表包含 `admin`、`user1`、`user2`，流程列表包含 `identity-demo`。自动执行还会检查可登录的张三、李四分别有两条和一条种子待办，且流程为开始、审批、结束。

## Doctor

自动执行通过 `flow-verify.sh doctor` 核验进程、端口归属、JAR 路径和摘要、种子与登录。只有看到 `DOCTOR OK` 才进入业务操作。手工排障时按顺序启动并检查独立实例，当前实例须与输出中的编号一致。

```bash
FLOW_VERIFY_RUN_ID=api-manual FLOW_VERIFY_PORT=19453 .claude/skills/verify-flow-engine-api/scripts/flow-verify.sh launch
FLOW_VERIFY_RUN_ID=api-manual .claude/skills/verify-flow-engine-api/scripts/flow-verify.sh doctor
```

## Drive

执行单页时直接使用[功能索引](./features/README.md)中的命令，每个命令创建自己的实例。自动脚本按登录用户分别向 `POST /user/login` 获取令牌，使用原始 `Authorization` 值。工作流、节点、动作、用户和记录 ID 全部从运行时读取。仅沙箱隔离页使用正式提供的 `mockKey` 参数。

手工排障可在体检成功后读取流程选项，完成后执行下方清理命令。

```bash
FLOW_VERIFY_RUN_ID=api-manual .claude/skills/verify-flow-engine-api/scripts/flow-verify.sh api GET /api/query/workflow/options
```

## Evidence

全量示例的证据位于 `artifacts/verify-flow-engine-api/api-all/`，单页目录由对应 `--run-id` 指定。

- `launch.txt`、`doctor.txt`、`cleanup.txt` 记录实例来源、检查和清理结果。查看 `summary.json` 的 `git` 和 `jarSha256` 可比对运行基线。
- 每个编号 JSON 包含方法、路径、账号、请求体、HTTP 状态、下载文件名及响应。自动脚本隐藏密码和登录令牌，不存认证头。手工调用 `flow-verify.sh capture` 保留原始内容，仅可在本机查看，禁止发布含凭据的原始材料。
- 成功以业务响应及副作用为准。例如审批后同时核对已办、待办与流程状态，版本切换后重新加载标题，脚本发布后检查重复发布结果。错误用例须同时满足预期 HTTP 状态及业务错误码。
- 已映射入口见[结果说明](./features/README.md#可复查的结果)。全量执行遇到新增的未覆盖入口会失败。若运行中断，保留退出信息与已有结果，检查失败页的前置条件后再用新编号运行。

## Cleanup

自动执行退出时核对 JAR、端口和进程命令行，只停止本轮实例，删除临时数据库与登录状态，并逐个确认编号证据仍存在。手工排障实例使用以下命令。

```bash
FLOW_VERIFY_RUN_ID=api-manual .claude/skills/verify-flow-engine-api/scripts/flow-verify.sh cleanup
```

## Helpers

- [verify-api](./scripts/verify-api) 是功能页执行入口，支持 `--feature all` 或功能页文件名去掉 `.md`。不可使用 `python3 -O` 或 `PYTHONOPTIMIZE` 关闭断言。
- [flow-verify.sh](./scripts/flow-verify.sh) 负责生命周期，也支持手工 `login`、`api`、`capture`、`snapshot`、`evidence-dir`、`user-id`、`workflow-id`。手工模式的默认状态根目录为 `/tmp/flow-engine-verify`，证据目录为本技能下的 `evidence`。自动执行另设私有状态目录和仓库下的证据目录。
- 使用 `FLOW_VERIFY_JAR` 指定绝对路径，`FLOW_VERIFY_TIMEOUT` 设置就绪等待秒数。手工操作可用 `VERIFY_ACTOR` 选择已登录账号，`FLOW_VERIFY_IDENTITY` 附加身份头。使用非默认配置后必须重新体检。

[verify-restart](./scripts/verify-restart) 复用接口驱动和本机 `scripts/server.jar`，独立核验[延迟任务跨进程恢复](../../../.cursor/skills/verify-flow-engine/features/workflow.md)。两次启动使用同一隔离 H2，进程停止期间从示例 JAR 读取 H2 驱动，以只读方式核验任务表。程序结束后清理本轮临时库。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-restart --run-id delay-restart --port 19453
```
