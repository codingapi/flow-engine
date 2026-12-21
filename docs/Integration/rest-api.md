# REST API

引擎提供两层 REST API：命令操作（`flow-engine-starter-api`）与查询（`flow-engine-starter-query`）。响应统一使用外部框架的 `Response` / `SingleResponse<T>` / `MultiResponse<T>` 包装。

## 1. 操作人解析规则（两个 Controller 通用）

`FlowRecordController` 与 `FlowRecordQueryController` 均实现「mockKey 分流 + operatorId 覆盖」：

```
mockKey 请求参数 → 存在且有效 → 使用对应 MockInstance 的 FlowService（内存沙箱）
                → 存在但失效 → 返回 mock.instance.notFound（禁止回落生产数据）

operatorId 请求参数 → 存在 → 使用该 id 作为当前操作人
                   → 不存在 → UserContext.getInstance().current() 强转 IFlowOperator 取 userId
```

- `mockKey` 经 `MockInstanceFactory.getInstance().getRequiredMockInstance(key)` 解析；失效 key 显式报错，避免沙箱请求静默打到真实数据（见 [Mock 模式](./mock-mode.md)）。
- `operatorId` 覆盖便于无登录态集成与测试（如 curl 直接带 `?operatorId=1`）。

`operatorIdentity` 与 `operatorId` 对称（详见 [多身份参与](./operator-identity.md)），解析顺序为
**请求头 `X-Operator-Identity` → 请求参数 `operatorIdentity` → 登录操作者自身身份**：

```
X-Operator-Identity 请求头 或 operatorIdentity 请求参数
                 → 存在 → 先校验后作为当前身份（空串 = 显式默认身份）
                 → 不存在且 operatorId 存在 → 归默认身份（避免人员与身份错配）
                 → 都不存在 → 取登录操作者自身身份
```

- 命令接口携带它，决定**本次操作身份**（写入 `create_operator_identity` / `submit_operator_identity`）与脚本上下文；
- 查询接口携带它**不改变返回范围**（默认跨身份），需要按身份收敛时另传 `identityScope=LOCKED`（见第 4 节）；
- 非法值（超长、含 `#`、含控制字符）在入口即被拒绝。

## 2. 命令操作（`/api/cmd/record`）

`flow-engine-starter-interface/api/src/main/java/com/codingapi/flow/api/controller/FlowRecordController.java`

| 方法 | 路径 | 请求体/参数 | 响应 | 说明 |
|---|---|---|---|---|
| GET | `/api/cmd/record/detail` | query `id` | `SingleResponse<FlowContent>` | 流程详情（含当前节点/表单/动作/历史/待办列表） |
| POST | `/api/cmd/record/processNodes` | `FlowProcessNodeRequest` | `MultiResponse<ProcessNode>` | 流程流转节点预览 |
| POST | `/api/cmd/record/create` | `FlowCreateRequest` | `SingleResponse<Long>` | 发起流程，返回首条记录 id |
| POST | `/api/cmd/record/action` | `FlowActionRequest` | `SingleResponse<ActionResponse>` | 执行动作（通过/拒绝/加签/减签/委派/退回/转办/自定义/保存） |
| POST | `/api/cmd/record/precheck` | `FlowActionPrecheckRequest` | `MultiResponse<FlowActionPrecheckResult>` | 动作只读预检：返回每条记录本次提交的人工分支/下游审批人设定需求（不落库、不推进、不产生事件） |
| POST | `/api/cmd/record/subProcess/reset` | `FlowSubProcessResetRequest` | `Response` | 子流程数据重置（独立接口，需子流程节点开启重置能力） |
| POST | `/api/cmd/record/reissue` | `FlowReissueRequest` | `SingleResponse<Long>` | 已完成流程二次发起（仅流程管理员），返回新流程记录 id |
| POST | `/api/cmd/record/forceSync` | `FlowForceSyncRequest` | `SingleResponse<FlowForceSyncResult>` | 运行中实例强制同步最新流程设计（按选中实例换绑运行时快照） |
| POST | `/api/cmd/record/urge` | `IdRequest` | `Response` | 催办 |
| POST | `/api/cmd/record/revoke` | `IdRequest` | `Response` | 撤销 |
| POST | `/api/cmd/record/delete` | `IdRequest` | `Response` | 删除（仅未流转实例，开始节点） |

### 2.1 异常触发（`errorTrigger`）的三种语义

`ErrorThrow` 按脚本返回值分流，兼容以下写法：

| 脚本返回 | 类型 | 提交时行为 |
|---|---|---|
| `'节点id'` 或 `[type:'node', node:'节点id']` | NODE | 跳转到指定节点 |
| `[1,2]` / `1` 或 `[type:'operators', operators:[1,2]]` | OPERATORS | 使用指定人员兜底 |
| `[type:'prompt', message:'...']` | PROMPT | 阻断本次操作，抛 `validation.node.operatorEmpty` 并回滚 |

默认脚本已改为 PROMPT（`ScriptDefaultConstants.SCRIPT_DEFAULT_ERROR_TRIGGER`），文案可由业务方实现 `IScriptRegistry#getErrorTriggerScript` 并调用 `ScriptRegistryContext#setRegistry` 覆盖。

## 3. 流程设计（`/api/cmd/workflow`）

`flow-engine-starter-interface/api/src/main/java/com/codingapi/flow/api/controller/WorkflowController.java`

| 方法 | 路径 | 请求体/参数 | 响应 | 说明 |
|---|---|---|---|---|
| GET | `/api/cmd/workflow/meta` | query `id`（workCode） | `SingleResponse<WorkflowMeta>` | 流程元数据（子流程配置下拉使用） |
| GET | `/api/cmd/workflow/load` | query `id` | `SingleResponse<JSONObject>` | 加载设计器 JSON，脚本字段为 `{key, content}` |
| POST | `/api/cmd/workflow/save` | `JSONObject`（设计器 JSON） | `SingleResponse<JSONObject>` | 保存流程（带 `versionName` 时创建版本），返回回填 key 后的设计器 JSON |
| POST | `/api/cmd/workflow/create` | — | `SingleResponse<JSONObject>` | 创建空流程（开始+结束节点，脚本字段为 `{key, content}`，不写脚本行） |
| POST | `/api/cmd/workflow/import` | `{ "file": "<flow json>", "mode": "INCREMENTAL \| REPLACE" }` | `SingleResponse<String>` | 导入流程（默认增量），返回 workId；REPLACE 只替换流程/版本定义，不物理删除旧脚本行 |
| GET | `/api/cmd/workflow/export` | query `id` | 文件下载 | 导出流程 JSON |
| POST | `/api/cmd/workflow/remove` | `IdRequest` | `Response` | 删除流程 |
| POST | `/api/cmd/workflow/changeState` | `IdRequest` | `Response` | 启用/停用流程 |
| POST | `/api/cmd/workflow/changeVersion` | `IdRequest`（versionId） | `Response` | 切换当前版本 |
| POST | `/api/cmd/workflow/deleteVersion` | `IdRequest`（versionId） | `Response` | 删除版本 |
| POST | `/api/cmd/workflow/updateVersionName` | `WorkflowUpdateVersionNameRequest` | `Response` | 更新版本名 |
| POST | `/api/cmd/workflow/create-node` | `NodeCreateRequest{ type }` | `SingleResponse<Map>` | 创建设计器节点（块节点自动带 2 个分支，脚本字段为 `{key, content}`） |
| POST | `/api/cmd/workflow/create-custom-action` | — | `SingleResponse<Map>` | 创建自定义动作默认配置（脚本字段为 `{key, content}`） |
| POST | `/api/cmd/workflow/mock` | — | `SingleResponse<String>` | 创建 Mock 沙箱，返回 mockKey（需流程管理员） |
| POST | `/api/cmd/workflow/cleanMock` | `IdRequest` | `Response` | 清理 Mock 沙箱 |
| GET | `/api/cmd/workflow/exists` | query `code` | `SingleResponse<Boolean>` | 判断流程编码是否存在 |

- `load` 的 `id` 不存在时抛 `FlowNotFoundException.workflow(id)`，响应 errCode 为 `notFound.workflow.definition`，不再返回 200 + NPE 报文。
- `save` 落库前递归校验节点：`id` 非空且全流程唯一（含 `blocks` 内嵌节点）；重复 id 返回 `validation.node.idDuplicate`。分支汇聚中复用的同一节点实例按对象身份放行。

## 4. 查询（`/api/query/record`）

`flow-engine-starter-interface/query/src/main/java/com/codingapi/flow/query/controller/FlowRecordQueryController.java`

| 方法 | 路径 | 参数 | 响应 | 说明 |
|---|---|---|---|---|
| GET | `/api/query/record/list` | `SearchRequest`（current/pageSize） | `MultiResponse<FlowRecordContent>` | 全部流程记录（按 id 降序，不区分人员/身份） |
| GET | `/api/query/record/todo` | `SearchRequest` + 身份参数（见下） | `MultiResponse<FlowRecordContent>` | 我的待办（默认跨身份） |
| GET | `/api/query/record/notify` | 同上 | `MultiResponse<FlowRecordContent>` | 我的抄送（默认跨身份） |
| GET | `/api/query/record/done` | 同上 | `MultiResponse<FlowRecordContent>` | 我的已办（默认跨身份） |
| GET | `/api/query/record/running` | `FlowInstanceQueryRequest`：`workCode`（必填）/ `title` / `current` / `pageSize` | `MultiResponse<FlowRecordContent>` | 指定流程编码下运行中的实例（强制同步选择范围） |

查询身份范围（`todo` / `done` / `notify` 通用）：

| 参数 | 取值 | 默认 | 说明 |
|---|---|---|---|
| `identityScope` | `ALL` / `LOCKED` | `ALL` | `ALL` 只按人员过滤（跨身份全量）；`LOCKED` 追加 `coalesce(identity,'') = :identity` |
| `lockIdentity` | `true` / `false` | `false` | 等价写法，`identityScope` 存在时以 `identityScope` 为准 |
| `operatorIdentity` | 任意合法身份 | 登录操作者身份 | 仅作为身份上下文，`ALL` 下不影响返回结果 |

同名请求头 `X-Identity-Scope` / `X-Lock-Identity` 优先于上述查询参数；`operatorIdentity` 同样接受请求头 `X-Operator-Identity`。

非法 `identityScope` 值在入口即报 `validation.parameter.identityScope`，避免拼写错误静默放宽范围。

`FlowRecordQueryService`（`flow-engine-framework/.../query/FlowRecordQueryService.java`）：

```java
public interface FlowRecordQueryService {
    Page<FlowRecordContent> findAll(PageRequest request);
    Page<FlowRecordContent> findTodoRecordPage(long userId, PageRequest request);
    Page<FlowRecordContent> findNotifyRecordPage(long userId, PageRequest request);
    Page<FlowRecordContent> findDoneRecordPage(long userId, PageRequest request);

    // 带身份的重载：均为 default，默认退化为上面的「只按人员」方法。
    // 需要 identityScope=LOCKED 生效时，实现方必须覆盖。
    default Page<FlowRecordContent> findTodoRecordPage(long userId, String identity, PageRequest request) { ... }
    default Page<FlowRecordContent> findNotifyRecordPage(long userId, String identity, PageRequest request) { ... }
    default Page<FlowRecordContent> findDoneRecordPage(long userId, String identity, PageRequest request) { ... }

    Page<FlowRecordContent> findRunningInstancePage(String workCode, String title, PageRequest request);
}
```

## 5. 流程查询（`/api/query/workflow`）

`flow-engine-starter-interface/query/src/main/java/com/codingapi/flow/query/controller/WorkflowQueryController.java`（直接基于 infra 的 JPA 仓储）

| 方法 | 路径 | 参数 | 响应 | 说明 |
|---|---|---|---|---|
| GET | `/api/query/workflow/list` | `SearchRequest` | `MultiResponse<WorkflowEntity>` | 流程列表；`pageSize <= 0` 时按 20 查询 |
| GET | `/api/query/workflow/options` | — | `MultiResponse<WorkflowOption>` | 流程下拉选项 |
| GET | `/api/query/workflow/versions` | query `id`（workId） | `MultiResponse<WorkflowVersionOption>` | 流程版本列表 |
| GET | `/api/query/workflow/permission/forceSync` | — | `SingleResponse<Boolean>` | 当前用户是否可执行「强制同步运行中实例」（仅流程管理员） |

## 6. 节点视图脚本（`/api/cmd/node-view`）

`flow-engine-starter-interface/api/src/main/java/com/codingapi/flow/api/controller/NodeViewJavaScriptController.java`

| 方法 | 路径 | 参数/请求体 | 说明 |
|---|---|---|---|
| GET | `/api/cmd/node-view/getScript` | query `key` | 按缓存 key 获取节点视图 JS 内容 |
| POST | `/api/cmd/node-view/save` | JSON 请求体 | 保存节点视图 JS（`NodeViewJavaScript`，持久化经 `NodeViewJavaScriptRepository`） |

## 7. 脚本接口（`/api/script`）

由 `springboot-script-starter` 自动注册，流程侧只依赖 `FlowScriptRepositoryGateway` / `FlowScriptExecutorGateway`。

### 7.1 脚本内容与编译

| 方法 | 路径 | 请求体/参数 | 说明 |
|---|---|---|---|
| GET | `/api/script/{key}` | path `key` | 读取脚本正文 |
| POST | `/api/script` | `{ type, key?, content }` | 保存脚本：无 key 新建（框架生成 key），有 key 覆盖正文 |
| POST | `/api/script/draft` | `{ type, key?, content }` | 保存草稿；流程设计器不调用 |
| POST | `/api/script/{key}/publish` | path `key` | 立即发布草稿；重复发布不报错 |
| POST | `/api/script/compile` | `{ content, cache }` | 语法校验，不落库 |
| POST | `/api/script/execute` | `{ type, content, binds, args }` | 按元数据执行脚本 |

### 7.2 脚本元数据

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/script/metadata` | 全部元数据 |
| GET | `/api/script/metadata/{type}` | 指定 `metaType` 的元数据（方法名、返回类型、请求对象、绑定） |
| GET | `/api/script/metadata/{type}/schema` | 指定 `metaType` 的参数 JSON Schema（编辑器变量提示） |

### 7.3 兼容接口（`/api/groovy-script`）

兼容层默认开启，供既有前端与 curl 调用：

| 方法 | 路径 | 请求体/参数 | 说明 |
|---|---|---|---|
| POST | `/api/groovy-script/compile` | `{ script, cache }` | 编译脚本 |
| GET | `/api/groovy-script/getScript` | query `key` | 获取脚本正文 |
| GET | `/api/groovy-script/getMetadata` | query `key` | 按 key 获取元数据 |
| POST | `/api/groovy-script/save` | `{ key, script }` | 保存脚本（只覆盖已存在的 key） |

> 流程设计器使用 `/api/script/compile` 与 `/api/script/metadata/{type}`；脚本正文随流程定义一起提交，不按 key 即时保存。

## 8. 请求/响应结构

### `FlowCreateRequest`

```json
{
  "workCode": "leave_flow",
  "actionId": "开始节点 SAVE 动作 id",
  "formData": { "days": 3, "reason": "年假" },
  "workTitle": "张三的请假申请",
  "parentRecordId": 0,
  "operatorId": 1001,
  "operatorIdentity": "department1",
  "operatorSelectMap": { "approvalNodeId": [1002, 1003] },
  "operatorSelectOperators": { "approvalNodeId": [{ "operatorId": 1002, "identity": "department1" }] }
}
```

- `workTitle`：流程实例标题；为空时回落到流程定义标题。
- `parentRecordId`：子流程父记录 id，由引擎在创建子流程时赋值；外部发起保持 0。
- `operatorIdentity`：本次发起身份，落库到 `create_operator_identity`（REST 层实际以请求头 `X-Operator-Identity` 优先）。
- `operatorSelectMap`：发起人设定操作人（`OperatorLoadStrategy.INITIATOR_SELECT` 节点），key 为节点 id，value 为操作人 id 列表（默认身份）。
- `operatorSelectOperators`：携带身份的同一能力，元素为 `(operatorId, identity)`；**优先于** `operatorSelectMap`，同一人员的两个身份不会被合并。

### `FlowActionRequest`

```json
{
  "recordId": 123,
  "formData": { "days": 3 },
  "advice": {
    "actionId": "PASS 动作 id",
    "advice": "同意",
    "signKey": "签名",
    "operatorId": 1001,
    "operatorIdentity": "department1",
    "forwardOperatorIds": [1002],
    "manualNodeId": "人工选择分支节点 id",
    "backNodeId": "退回目标节点 id",
    "operatorSelectMap": {},
    "operatorSelectOperators": {}
  }
}
```

- `actionId` 决定执行动作（PASS/REJECT/ADD_AUDIT/REDUCE_AUDIT/DELEGATE/RETURN/TRANSFER/CUSTOM/SAVE）。
- 操作人与身份在 `advice` 内（`operatorId` / `operatorIdentity`），`FlowActionRequest` 顶层没有这两个字段；为兼容旧调用方，REST 层会用 `operatorId` 请求参数与当前身份覆盖 `advice` 中的值。
- `forwardOperatorIds`：加签/减签/委派/转办的目标操作人。
- `backNodeId`：退回动作的目标节点（仅 Start/Approval/Handle 可退回）。
- 减签每次只能处理一条记录，目标必须是该流程实例当前节点的其他待审批人。

### `FlowActionPrecheckRequest`（动作只读预检）

```json
{
  "records": [
    {
      "recordId": 123,
      "formData": { "days": 3 },
      "advice": {
        "actionId": "PASS 动作 id",
        "advice": "同意",
        "signKey": "签名",
        "operatorId": 1001,
        "operatorIdentity": "department1",
        "forwardOperatorIds": [1002],
        "manualNodeId": "人工选择分支节点 id",
        "backNodeId": "退回目标节点 id"
      }
    }
  ]
}
```

- 每条记录字段与 `FlowActionRequest` 对齐，但**不接收** `operatorSelectMap` / `operatorSelectOperators`；`operatorId` 与 `operatorIdentity` 由 REST 层按当前会话覆盖；
- 输入校验与 `/action` 保持一致：`records` 非空、每条 `recordId` / `formData` / `advice` 必填，`advice` 校验 `actionId`、`operatorId` 与意见长度上限，并按同一顺序校验操作人、待办记录、流程运行时、办理权限、节点动作与会话；
- 校验口径通过 `FlowSessionVerifyScope.PRECHECK` 显式表达：跳过弹框输入字段（`advice` 意见必填、`signKey` 签名必填）校验，但保留权限、记录状态、动作存在且启用、业务表单必填（`FlowSession.verifyFormData()`）等校验；正式 `/action` 仍按 `FlowSessionVerifyScope.SUBMIT` 校验全部要求；
- 响应为 `MultiResponse<FlowActionPrecheckResult>`，每条结果为 `{ "recordId": 123, "manualNodeSelectRequired": false, "manualNodeOptions": [], "options": [NodeOption...], "confirmationUndetermined": false }`，`options` 结构与 `ActionResponse.options` 相同；
- `PassAction` 与静态可确定为 `triggerType=PASS` 的 `CustomAction` 会产生下游需求：预检与实际提交共用 `PassActionConfirmationResolver` / `ActionConfirmation` 计算需求，返回本次提交实际命中的 `APPROVER_SELECT` 节点（开始节点与 `PassAction` 一致，先包含 `INITIATOR_SELECT` 节点），`SCRIPT` 模式或不命中审批人设定节点的记录返回空数组；自定义动作的脚本**不会被执行**，仅在静态可确定目标动作时对齐；
- 当 `CustomAction` 的脚本无法静态判定目标动作（动态表达式、多个 `return`、前端事件等）时，返回 `confirmationUndetermined: true`（`options` / `manualNodeOptions` 为空），客户端不得视为「无需确认」直接提交，应回退到正式提交/独立选择弹框流程；
- 与 `PassAction` 的人工节点分支口径一致：若唯一直接下游为 `ManualNode` 且 `advice.manualNodeId` 为空、节点存在 blocks，则本次提交第一步实际需要人工选择分支（`MANUAL_NODE_SELECT`）——预检返回 `manualNodeSelectRequired: true`、`manualNodeOptions` 为可选分支（结构与 `ActionResponse.options` 相同）、`options` 为空；客户端不得把这类记录当作可直接合并批量选人，应提示逐条选择分支后办理；携带 `advice.manualNodeId` 再次预检时，按所选分支返回其下游操作人需求（无需求返回空 `options`）；
- 严格只读：不落库、不推进流程、不产生事件，也不写入审批人分配；候选范围按每条记录各自的 `formData` 与 `advice`（如 `manualNodeId`）计算。

### `FlowSubProcessResetRequest`（子流程数据重置，独立接口）

```json
{
  "recordId": 456,
  "operatorId": 1001,
  "resetInstanceProcessIds": ["选中重建的子流程实例流程id"],
  "advice": "重置说明"
}
```

- `operatorId` 必填（`verify()` 强制大于 0，缺失抛 `FlowValidationException.required("operatorId")`）。

- 重置不属于审批动作，不经过 `/action` 接口；仅当子流程节点开启 `resettable` 能力且当前待办位于其下游时可调用。
- 无需指定子流程节点：由选中实例流程id定位其所属聚合组，选中实例须同属一个已放行且未取代的聚合组。

### `FlowReissueRequest`（已完成流程二次发起）

```json
{
  "sourceRecordId": 789,
  "operatorId": 1001,
  "operatorIdentity": "department1",
  "formData": { "days": 3 },
  "advice": "补充材料后重新发起"
}
```

- `sourceRecordId` 必须是已正常完成的流程记录；源记录只读，不迁移、不作废；
- `formData` 为空时复制源记录表单；
- `operatorId` 与 `operatorIdentity` 由接口层按当前会话覆盖。

### `FlowForceSyncRequest`（强制同步运行中实例）

```json
{
  "workCode": "leave_flow",
  "processIds": ["选中同步的流程实例 processId"],
  "operatorId": 1001,
  "operatorIdentity": "department1"
}
```

- 仅流程管理员可调用；
- 只换绑选中实例的运行时快照，未选中的实例保持原快照；
- 同步前校验选中实例结构与最新设计一致。
- 流程详情 `FlowContent.resetSubProcess` 标识字段表明当前记录是否具备该能力，前端据此提供交互。

### `ActionResponse`

```json
{
  "responseType": "MANUAL_NODE_SELECT | OPERATOR_SELECT",
  "options": [
    { "id": "nodeId", "name": "节点名", "type": "APPROVAL", "display": true,
      "operators": [{ "userId": 1, "name": "张三", "flowManager": false }],
      "maxOperatorCount": -1 }
  ]
}
```

- `MANUAL_NODE_SELECT`：通过后需要选择人工节点分支。
- `OPERATOR_SELECT`：下一节点为发起人设定操作人（`INITIATOR_SELECT`）或下游审批人设定（`APPROVER_SELECT`），需要选择操作人（`operators` = 可选范围，为空表示不限范围，`maxOperatorCount` = 最大可选人数，-1 不限制）。

### `FlowContent`（详情响应）

| 分组 | 字段 |
|---|---|
| 标识 | `recordId` / `processId` / `workId` / `workTitle` / `workDescription` / `workCode` / `createTime` |
| 节点与视图 | `nodeId` / `nodeType` / `nodeName` / `title` / `view` / `code` / `viewTitle` |
| 表单 | `form`（FlowForm 元数据） / `fieldPermissions` |
| 意见与签名 | `adviceRequired` / `signRequired` / `adviceHidden` |
| 动作 | `actions`（当前可见） / `actionList`（全部） |
| 人员 | `createOperator` / `currentOperator` / `currentNodeOperators` |
| 待办与状态 | `todos` / `mergeable` / `flowState` / `recordState` |
| 其他 | `histories` / `nodes` / `backNodes` / `revoke` / `urge` / `resetSubProcess` / `reissue` |

| 字段/标记 | 说明 |
|---|---|
| `currentNodeOperators` | 当前节点实例仍待审批的人员（去重、排除当前操作人、含未激活隐藏记录）；减签候选人来源，按单条记录计算，不可跨流程合并 |
| `actions[].batchable` | 是否支持合并批量提交（当前仅 `REDUCE_AUDIT` 为 `false`）；仅响应附加、不落库；旧服务端缺省按 `true` |
| `resetSubProcess` | 当前待办位于开启重置能力且已汇聚完成的子流程锁定节点时为 `true` |
| `reissue` | 已完成流程且当前操作人为流程管理员时为 `true`（可二次发起） |
| 合并审批展示 | `mergeable && todos.length > 1` 时隐藏 `batchable=false` 的动作；进入单条流程后按该记录的 `actions` / `currentNodeOperators` 展示并提交 |

### `FlowRecordContent`（列表响应，字段摘要）

```
processId / workflowRuntimeId / workTitle / workCode / nodeId / nodeType / nodeName
title / readTime / currentOperatorId / currentOperatorName / currentOperatorIdentity
submitOperatorId / submitOperatorName / submitOperatorIdentity
createOperatorId / createOperatorName / createOperatorIdentity
handleOperatorId / handleOperatorName / handleOperatorIdentity
createTime / todoKey / margeCount / mergeable
recordId / timeoutTime / recordState / flowState / notify
```

> `currentOperator*` 是待办**归属人**（办结后不变）；`handleOperator*` 是**实际办理人**（办结动作写入）。
> 已办列表展示「谁以什么身份办理」应优先取 `handleOperator*`，该字段为空时回退 `currentOperator*`。

## 9. 响应包装

| 类 | 结构 |
|---|---|
| `Response` | `{ success: boolean, errCode, errMessage }` |
| `SingleResponse<T>` | `{ data: T, success, ... }` |
| `MultiResponse<T>` | `{ data: T[], total, success, ... }` |

异常统一为 `LocaleMessageException` 体系（`FlowException` 的 6 个子类，见 [扩展点](./extension-points.md#异常体系)），错误码见各异常工厂方法。
