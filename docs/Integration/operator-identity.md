# 多身份参与（Operator Identity）

> 面向业务项目的集成说明，对应 issue #288（身份标识）与 issue #297（身份语义收口）。
> 引擎只负责**透传、存储与比较**身份标识，不解释其业务语义，也不内建组织模型。
> 身份**默认不作为办理权限**：它服务脚本与留痕，不阻断「同一个人办理自己的待办」（见 4.4 / 4.6）。

## 1. 解决什么问题

一个用户可能同时隶属多个部门（或身兼多个岗位），在不同事项上以不同身份参与流程：

| 差异类型 | 例子 |
|----------|------|
| 节点 / 分支差异 | user1 在 department1 发起需要「组长审核」，在 department2 发起则直接「部门经理审核」 |
| 人员差异 | department1 的经理是 boss1，department2 的经理是 boss2 |
| 待办差异 | user1 在 department1 / department2 各有一条待办，不能合并成一条（`STRICT` 模式；`USER_ONLY` 下按人合并） |

0.2.x 的引擎只认 `userId`：记录、待办、权限判定全部按 userId 比较，上述场景无法表达。

## 2. 模型

身份标识是一个**不透明字符串**，由下游定义取值，框架只做四件事：

1. 从 `IFlowOperator#getIdentity()` 读取；
2. 落库到流程记录与待办；
3. 在需要区分参与人时按 `(userId, identity)` 比较——**是否把身份作为「能否办理」的条件由匹配模式决定**
   （默认只比 `userId`，见 4.4 / 4.6）；
4. 透传给 Groovy 脚本与 REST 响应。

约定：`null` 与空串等价，均表示**默认身份**（`OperatorIdentity.DEFAULT`）。未启用多身份的业务、以及 0.3.0 之前的历史数据，全部落在默认身份上，行为与历史完全一致。

```java
public interface IFlowOperator extends IUser {

    long getUserId();

    String getName();

    boolean isFlowManager();

    IFlowOperator forwardOperator(GroovyScriptRequest request);

    /**
     * 身份标识，空串表示默认身份。框架不解释语义。
     */
    default String getIdentity() {
        return OperatorIdentity.DEFAULT.value();
    }
}
```

`getIdentity()` 是 `default` 方法，**下游存量实现类无需改动即可编译**。

> 身份只保存 `identity` 这一个不透明字符串：不落库附加属性、不冻结身份名称。
> 需要「部门名称」等展示信息时，由宿主持有身份 → 名称的映射自行渲染，框架不提供该字段。

## 3. 下游需要做什么

### 3.1 实现身份（可选）

```java
public class User implements IFlowOperator {

    private String identity;   // 运行期选择，通常不落用户主表

    @Override
    public String getIdentity() {
        return identity;
    }
}
```

### 3.2 让网关按身份返回操作者（关键）

```java
@Override
public IFlowOperator get(long id, String identity) {
    User user = userRepository.getUserById(id);
    if (user == null || OperatorIdentity.of(identity).isDefault()) {
        return user;
    }
    // 必须复制：直接改写实体会污染持久化上下文 / 线程缓存，导致同一 id 的两个身份互相覆盖
    return user.withIdentity(identity);
}
```

> `get(long, String)` 在接口上是 `default` 方法，默认退化为 `get(id)`（忽略身份）。**不实现它时，请求里声明的身份不会被写入记录** —— 引擎的身份来源是操作者对象本身，而不是请求参数。多身份场景必须实现此方法。

批量取人同样提供了两个 `default` 重载，用于流程树与人员设定场景（建议一并覆盖，避免同一批人按身份回查时退化为默认身份）：

| 接口 | 新增方法 | 未覆盖时的行为 |
|------|----------|----------------|
| `FlowOperatorGateway` | `findByIds(List<Long>, String)` | 退化为 `findByIds(ids)` |
| `IRepositoryHolder` | `findOperatorByIds(List<Long>, String)` | 退化为 `findOperatorByIds(ids)` |
| `IRepositoryHolder` | `getOperatorById(long, String)` | 退化为 `getOperatorById(id)` |

> 引擎做了两层兜底，保证「没覆盖」不会静默丢身份：
>
> 1. **单条路径**：`GatewayContext#getFlowOperator(id, identity)`、发起（`FlowCreateService`）与审批（`FlowActionService`）三个入口都会做运行期检查——请求声明了非默认身份、但回查到的操作者身份为空时，按 `(人员id, 身份)` 去重输出一条 WARN；
> 2. **批量路径**：`GatewayContext#findByIds(ids, identity)` 发现批量结果身份不符时，逐条回退到单条按身份取人（正确实现会返回带身份的副本，未实现则触发上面的 WARN），同时不把身份不符的对象登记进线程缓存，避免污染后续按身份的读取。

### 3.3 请求声明身份

REST 接口通过**请求头** `X-Operator-Identity` 声明当前身份（issue #301）：未传时取当前登录操作者的身份；
若同时用 `operatorId` 覆盖了人员，身份归默认身份（避免出现「人员与身份错配」的副本）。
显式选择「默认身份」时传空值（`X-Operator-Identity:`），与「未携带」区分。

> ⚠️ **不要用 query 参数 `operatorIdentity` 传身份**：引擎的部分查询接口（如 `/api/query/workflow/list`）
> 用 `SearchRequest` 接收请求，会把所有 query 参数当作实体过滤字段解析，多一个 `operatorIdentity` 就会抛
> `Field operatorIdentity not found in class hierarchy`，页面直接 500。
> 为兼容旧调用方，服务端仍保留 query 读取（非 `SearchRequest` 接口可用），但请求头优先。

```bash
# 以 department1 的身份发起（身份随记录落库：create_operator_identity）
curl -X POST 'http://host/api/cmd/record/create' \
     -H 'X-Operator-Identity: department1' \
     -H 'Content-Type: application/json' -d '{...}'

# 查看待办：默认跨身份，X-Operator-Identity 只是「本次操作身份」上下文，不影响返回范围
curl 'http://host/api/query/record/todo?operatorId=1' -H 'X-Operator-Identity: department1'

# 只想看「落在 department1 下」的待办时，显式锁定身份（见 4.3）
curl 'http://host/api/query/record/todo?operatorId=1' \
     -H 'X-Operator-Identity: department1' \
     -H 'X-Identity-Scope: LOCKED'
```

| 请求头 | 取值 | 说明 |
|---|---|---|
| `X-Operator-Identity` | 身份标识 / 空串 | 当前操作/查看的身份，空串表示显式默认身份 |
| `X-Identity-Scope` | `ALL` / `LOCKED` | 查询范围：默认跨身份，`LOCKED` 只看当前身份 |
| `X-Lock-Identity` | `true` / `false` | `X-Identity-Scope` 的等价简写 |

编程式 API 中对应各请求对象的 `operatorIdentity` 字段：

| 请求对象 | 字段 |
|----------|------|
| `FlowCreateRequest` | `operatorIdentity` |
| `FlowAdviceBody`（`FlowActionRequest.advice`） | `operatorIdentity` |
| `FlowRevokeRequest` / `FlowDeleteRequest` / `FlowUrgeRequest` | `operatorIdentity` |
| `FlowDetailRequest` / `FlowProcessNodeRequest` | `operatorIdentity` |
| `FlowReissueRequest` / `FlowForceSyncRequest` / `FlowSubProcessResetRequest` | `operatorIdentity` |

**为节点指定同一人的多个身份**：`INITIATOR_SELECT` / `APPROVER_SELECT` 节点原有 `operatorSelectMap`（`节点ID -> List<Long>`）无法表达「同一人员以两个身份参与」，新增 `operatorSelectOperators`（`节点ID -> List<OperatorKey>`），每项为 `(operatorId, identity)`：

```java
// 发起时指定（FlowCreateRequest）
createRequest.setOperatorSelectOperators(Map.of(approvalNodeId, List.of(
        OperatorKey.of(2L, "department1"),
        OperatorKey.of(2L, "department2"))));

// 审批意见里指定（FlowAdviceBody，用于「审批时选择下一步审批人」的节点）
advice.setOperatorSelectOperators(Map.of(nextNodeId, List.of(OperatorKey.of(3L, "department1"))));
```

- 同一人员的两个身份是**两项**参与人，不会被去重合并；完全相同的二元组才去重；
- `operatorSelectOperators` 优先于存量的 `operatorSelectMap`，两者都不传则不落分配关系；
- 存量调用方继续使用 `operatorSelectMap`，按默认身份处理，无需改动；
- 二次发起（reissue）会连同身份一起复制源流程的人员设定，避免重走后退化到默认身份。

### 3.4 在脚本中使用身份

**读取身份**：`GroovyScriptRequest` 提供三个函数（常用于条件脚本）：

| 脚本函数 | 含义 |
|----------|------|
| `getCurrentOperatorIdentity()` | 当前操作者身份 |
| `getCreatedOperatorIdentity()` | 流程发起人身份 |
| `getSubmitOperatorIdentity()` | 流程提交人身份 |

节点/分支差异（条件脚本）：

```groovy
def run(request) {
    // department1 需要组长审核，其他身份直接进入部门经理审批
    return request.getCurrentOperatorIdentity() == 'department1'
}
```

**产出参与人**（取人脚本，以及异常脚本的 `operators`）支持三种返回形态，允许在同一列表内混用（逐元素判定）：

| 形态 | 示例 | 身份来源 | 是否回查 |
|------|------|----------|----------|
| `List<Long>` | `return [1, 2]` | 默认身份 | 是（按默认身份批量） |
| `List<OperatorKey>` | `return [request.getCreatedOperatorKey()]` | `OperatorKey.identity()` | 是（按身份分组批量） |
| `List<IFlowOperator>` | `return [$bind.getOperatorByIdentity(2, 'department1')]` | 对象自带 `getIdentity()` | **否**，直接采用 |

约定：

- 三种形态由 `OperatorScriptResultResolver` 统一解析，回查按身份分组批量执行、结果按脚本返回顺序输出；
- 顶层可写单值（`return request.getCreatedOperatorId()`），按单元素处理；
- 非正数的人员 id（存量脚本用 `[-1]` 表示「无审批人」）会被跳过，不抛异常；
- 其他非法元素抛 `FlowValidationException`，消息带脚本类型、元素类型与元素内容（不再出现 `NumberFormatException`）。

**默认模板（issue #303 起）**：新建节点的取人脚本为

```groovy
// @SCRIPT_TITLE 流程创建者
// @SCRIPT_META {"type":"creator"}
def run(request){
    return [request.getCreatedOperatorKey()]
}
```

创建者以**发起时的身份**参与流程。存量流程定义里的旧脚本（`return [request.getCreatedOperatorId()]`）行为不变，仍落默认身份；需要身份时把脚本改为 `getCreatedOperatorKey()`。

构造带身份的人员标识：

| 脚本函数 | 返回 | 说明 |
|----------|------|------|
| `request.getCreatedOperatorKey()` | `OperatorKey` | 创建者 + 创建时身份 |
| `request.getCurrentOperatorKey()` | `OperatorKey` | 当前审批人 + 当前身份 |
| `request.getSubmitOperatorKey()` | `OperatorKey` | 提交人 + 提交时身份 |
| `$bind.getOperatorKey(userId, identity)` | `OperatorKey` | 只构造标识，不回查 |
| `request.findPreviousNodeOperators()` | `List<IFlowOperator>` | 上一节点实际审批人，含身份 |
| `$bind.getOperatorByIdentity(userId, identity)` | `IFlowOperator` | 回查得到带身份的操作者 |
| `request.findPreviousNodeOperatorIds()` | `List<Long>` | 上一节点审批人 id（不含身份，保留兼容） |

人员差异（审批人脚本）：

```groovy
def run(request) {
    def identity = request.getCreatedOperatorIdentity()
    if (identity == 'department1') return [request.getCreatedOperatorKey()]
    if (identity == 'department2') return [$bind.getOperatorKey(boss2Id, 'department2')]
    return [defaultBossId]
}
```

让某人以指定身份参与：

```groovy
def run(request) {
    // 让 user2 以 department1 的身份成为审批人（记录里落的就是 department1）
    return [$bind.getOperatorByIdentity(2, 'department1')]
}
```

复用上一节点审批人（含身份）：

```groovy
def run(request) {
    return request.findPreviousNodeOperators()
}
```

## 4. 引擎侧行为

### 4.1 记录与待办落库

| 表 | 新增列 |
|----|--------|
| `t_flow_record` | `create_operator_identity`、`submit_operator_identity`、`current_operator_identity`、`forward_operator_identity`、`interfered_operator_identity`、`handle_operator_identity` |
| `t_flow_todo_record` | `create_operator_identity`、`submit_operator_identity`、`current_operator_identity` |

「办理人」另有两列非身份字段（issue #306）：`handle_operator_id`、`handle_operator_name`，与 `handle_operator_identity` 一起记录**谁以什么身份办理了这条记录**。待办表不加这三列——待办尚未办理，没有办理人语义。

只存身份标识本身，**不落库任何附加属性**（避免为 5 组操作者各加一个 JSON 快照列，也避免身份名称被冻结在历史数据里）。展示名称仍取操作者姓名；需要展示身份名称时由宿主按 `identity` 自行映射。

升级脚本见 [sql/0.3.0-operator-identity.sql](./sql/0.3.0-operator-identity.sql)。

### 4.2 待办合并键（由匹配模式决定）

`FlowRecord#getTodoKey()` 的格式：

| 模式 | 身份 | 合并键 |
|------|------|--------|
| `USER_ONLY` | 任意 | `{operatorId}-{workRuntimeId}-{nodeId}`（身份不参与） |
| `STRICT` | 默认身份 | `{operatorId}-{workRuntimeId}-{nodeId}`（与 0.2.x 完全一致） |
| `STRICT` | 非空身份 | `{operatorId}-{workRuntimeId}-{nodeId}#{identity}` |

`USER_ONLY` 下身份不参与合并：身份只是脚本与留痕信息，同一个人的两个身份在同一节点是**一个参与人**，
否则同一个人会在待办列表里出现两条同样的待办。`STRICT` 下两个身份是独立参与人，必须分键，
其中默认身份保持历史格式是刻意的：升级瞬间仍在运行的流程，其存量待办行是旧格式键，
若统一改格式会导致新流转算出的键查不到旧行 → 重复生成待办、合并关系断裂。

> 切换匹配模式后，存量待办的键仍是旧格式，合并组会一分为二，属预期行为；
> 需要收拢时执行 `FlowTodoMigrateService` 重建待办快照。

### 4.3 查询范围（默认跨身份，可显式锁定）

身份不是权限，同一个人在不同身份下的待办都属于他自己。因此查询默认**按人员 id 返回全部身份**的数据：

- `/api/query/record/todo|done|notify` 默认不带身份条件，`operatorIdentity` 只作为身份上下文（展示、后续操作），不会隐式改变查询范围；
- 需要「锁定当前身份查看」时显式传 `identityScope=LOCKED`（或 `lockIdentity=true`），此时按 `coalesce(currentOperatorIdentity, '') = :identity` 过滤，历史 NULL 行视为默认身份；
- `identityScope` 只接受 `ALL` / `LOCKED`，其他值在入口即报参数错误，避免拼写错误静默放宽范围。

因此宿主始终携带 `operatorIdentity` 也不会导致待办「消失」——这是 issue #297 修正的关键行为。

**Mock 链路同口径**：带 `mockKey` 的 REST 调用走 `FlowRecordQueryMockService`，待办 / 抄送 / 已办同时保留「跨身份」与「按身份」两套重载，前端联调与真实库路径行为一致。

> **自定义查询实现注意**：`FlowRecordQueryService` 里带身份的三个方法是 `default` 方法，默认直接退化为「只按人员」的旧方法。
> 自己实现该接口（不用 starter-query 提供的 `FlowRecordQueryServiceImpl`）时，若不覆盖它们，
> `identityScope=LOCKED` 会**静默退化**为跨身份查询——功能看似正常，但「锁定身份查看」不生效。

### 4.4 办理权限判定（可配置模式）

「当前用户能否办理/撤回/催办/减签某条记录」统一由 `OperatorIdentityContext` 判定（原 `OperatorIdentityPolicy`，issue #311 P3 改名；它只持有模式，判定规则唯一落在 `OperatorKey#matches`），模式可配置：

| 模式 | 判定 | 适用 |
|------|------|------|
| `USER_ONLY`（starter 默认） | 只比 `userId` | 身份只服务脚本与留痕，同人换身份可互相办理 |
| `STRICT`（framework 默认） | 比 `userId + identity` | 需要把身份当作独立参与人隔离的场景 |

覆盖范围（不允许再出现散落的双条件判断）：

- 审批动作的参与人校验（`WorkflowStrategyManager#verifyOperator`）
- 撤销、删除、催办、子流程重置的记录归属校验
- 减签的目标匹配与「不能减自己」判定
- 加签的「是否已在待办队列中」查重（`USER_ONLY` 下同人换身份视为同一人，拒绝重复加签）
- 提交人 == 审批人的自动通过判定
- 流程干预人识别（`USER_ONLY` 下同人换身份不算干预）
- 详情页 `currentNodeOperators` 的去重与「排除当前操作人」判定

`OperatorManager`、操作者线程缓存、网关缓存的 `(userId, identity)` 键仍保持严格匹配——它们解决的是「取到哪一个带身份的操作者实例」，不是权限问题。

留痕口径（`USER_ONLY` 下同人换身份不算「被干预」，因此不会写 `interferedOperator*`）：

| 字段 | 语义 | 写入时机 |
|------|------|----------|
| `currentOperatorId/Name/Identity` | 这条待办的**归属**人（由取人脚本决定） | 记录生成时；办结后**不变** |
| `submitOperatorId/Name/Identity` | **创建这条记录时**的上游提交人 | 记录生成时 |
| `handleOperatorId/Name/Identity` | **本次办理人**——谁、以什么身份办的 | 办结动作（通过 / 拒绝 / 退回 / 转办 / 委派）；暂存与抄送刷新不写 |

因此「办结」不会改写归属身份，只额外留下办理人三元组。

> **issue #306 之前的行为**：办理动作不写任何身份字段，最后一步办理人身份**无处落地**——没有下游记录可以承载
> `submitOperator*`，于是「张三以 `department2` 审批通过」在库里只能看到 `department1`（待办归属）或默认身份。
> 中间节点只能跳一条到下游记录的 `submitOperatorIdentity` 间接推断，且要求下游是同一个人。
> 升级后请以 `handleOperator*` 作为「已办是谁办的」的唯一口径。

`FlowRecord#markHandleOperator(IFlowOperator)` 由办结动作显式调用，**不在 `update()` 内隐式写入**：`update()` 同时服务于
暂存（`SaveAction`，`pass=false`）与抄送刷新（`notifyRecord`），隐式写入会把暂存人、抄送接收人误记成办理人。

### 4.5 身份写入约束

落库前统一经 `OperatorIdentity.of(raw).validate()`：

| 约束 | 原因 |
|------|------|
| 长度 ≤ 64 | 与 DDL `VARCHAR(64)` 及实体 `@Column(length = 64)` 对齐 |
| 不含 `#` | 与待办合并键的身份后缀分隔符冲突 |
| 不含控制字符 | 内部缓存键以控制字符拼接 |

读取路径仍用宽松的 `OperatorIdentity.of(raw)`（仅把 `null`/空串归一化为默认身份，不做校验），历史数据不会被拦住；请求入口（REST 的两个 `operatorIdentity` 来源）同样会先经 `validate()` 校验，非法值在入口即被拒绝。

人员分配表 `t_flow_operator_assignment` **无需改表**：身份编码在 `operatorIds` JSON 列内。全部为默认身份时保持历史格式 `[1,2,3]`；存在非默认身份时写 `[{"operatorId":2,"identity":"department1"}]`，读取端同时兼容两种格式。

### 4.6 身份匹配模式配置（issue #297）

配置类 `com.codingapi.flow.properties.FlowProperties` 位于 `flow-engine-starter`，启动时由 `OperatorIdentityConfigurer` 写入 framework 的 `OperatorIdentityContext`：

```properties
# 不限制身份（starter 默认）：同一个人换身份仍可办理自己的待办
codingapi.flow.identity.match-mode=USER_ONLY

# 严格模式：办理时要求人员与身份都匹配（framework 未配置时的默认值）
# codingapi.flow.identity.match-mode=STRICT
```

- 只依赖 `flow-engine-framework`（不使用 starter）的接入方不配置时保持 `STRICT`，升级零感知；
- 通过 starter 接入时默认 `USER_ONLY`，如需恢复 #288 的隔离语义显式配 `STRICT`；
- 模式在启动时生效，不支持运行期热切换（避免同一实例内出现混合判定）。

## 5. 兼容性与限制

| 项 | 说明 |
|----|------|
| 存量数据 | 新列为 NULL，按默认身份读取，**无需回填** |
| 回滚 | 仅新增 nullable 列，旧版本不映射新列，可直接回滚 |
| 工作流定义 | 与身份无关，导入导出不受影响 |
| 身份长度 | ≤ 64 字符；内部参与人键以控制字符 `U+0001` 拼接（`OperatorKey.KEY_SEPARATOR`，不对业务暴露），身份本身不允许包含 `#`（待办合并键后缀保留字符），入口与落库双处校验 |
| 待办索引 | 实体未声明 `@Index`，大表请按 DDL 脚本手工加索引 |
| 默认取人脚本 | issue #303 起新建节点的默认脚本返回 `OperatorKey`（创建者以发起身份参与）；存量流程定义中的旧脚本不受影响，不迁移 |
| 办理人留痕 | issue #306 起 `handle_operator_*` 记录办理人与办理身份；存量记录为空，前端回退到 `current_operator_identity` 展示，行为与升级前一致；如需回填，按 `finish_time` 与下游 `submit_operator_*` 推断，引擎不做自动迁移 |
| 不做的事 | 引擎不建组织模型、不做身份授权校验（「user1 能否以 department1 身份操作」由业务侧保证）、不冻结身份名称 |

> 身份是一个**不透明字符串**，不要尝试在引擎里比较它的业务含义；需要「部门名称」等展示信息，由宿主维护 `identity → 名称` 的映射自行渲染（框架不提供附加属性字段）。

### 5.1 启用身份的时机（重要）

「存量数据无需回填」只说明**数据**是兼容的，不代表**行为**会自动兼容。在 `STRICT` 模式下，判定与查询口径是
`(人员id, 身份)` 严格匹配，因此当某个用户开始携带非空身份后，他在存量「默认身份」数据上的表现是：

| 场景 | 表现 |
|------|------|
| 待办 / 已办 / 抄送列表 | 存量默认身份记录**不再出现在该身份的列表里**（按身份隔离的必然结果） |
| 处置存量待办 | 记录身份为默认身份，当前身份 != 默认身份 → 判权不通过，操作被拒绝 |
| 待办合并 | 旧格式键（无 `#identity`）与新键不互通，不会合并到同一条待办（`STRICT`；`USER_ONLY` 按人合并，不受影响） |

> 上表是 `STRICT` 模式下的表现。**starter 默认的 `USER_ONLY`（issue #297）下前两条不成立**：
> 列表按人员跨身份返回、判权只比人员，因此打开身份不需要过渡窗口；只有显式配置 `STRICT`
> 或查询传 `identityScope=LOCKED` 时才回到上表口径（详见 4.3 / 4.6）。

**在 `STRICT` 模式下不要在全量用户上一次性打开身份。** 推荐三种过渡方式：

1. **先用 `USER_ONLY`**（starter 默认）：列表跨身份、判权只比人员，存量默认身份待办与新建的带身份事项可以同时办理，
   不需要停机或回填；确认业务上确实需要「身份作为独立参与人」时再切 `STRICT`（最省事，推荐）；
2. **只对新流程启用**：存量在途流程继续以默认身份办结，新流程带身份发起；
3. **一次性回填**：把运行中流程的 `*_operator_identity` 回填为操作者当期身份，需要停机窗口与全量校验。

前端应提供「选择 / 切回默认身份」的入口（示例工程见 5.2）：`STRICT` 或锁定身份查看时，用户仍能处理存量事项；
默认 `USER_ONLY` 下它的作用是声明**本次操作身份**（脚本上下文与留痕），不影响能看到哪些数据。

> **默认取人脚本升级（issue #303）**：新建节点的默认取人脚本已从 `[request.getCreatedOperatorId()]`
> 改为 `[request.getCreatedOperatorKey()]`，创建者以**发起时的身份**参与。因此同一条流程在升级前后发起的实例，
> 创建者节点的身份可能不同（旧实例为默认身份）。这是「身份跟随发起上下文」的预期行为，不做数据迁移；
> 存量流程定义中的脚本文本是独立保存的，不会被自动改写。

### 5.2 示例工程如何验证

`flow-engine-example` + `flow-frontend` 的 `apps/app-pc`（PC）与 `apps/app-mobile`（移动端）都已打通端到端验证，
**首次启动会自动生成一套演示数据**（`IdentityDemoInitializer`，流程编码 `identity-demo`，已有该流程时跳过，不重复造数）：

| 账号 | 密码 | 待办（审批人 · 身份） |
|------|------|----------------------|
| `user1`（张三） | `123456` | 张三 · 默认身份 / 张三 · `department1` |
| `user2`（李四） | `123456` | 李四 · `department2` |
| `admin` | `admin` | 无（三条流程的发起人） |

验证步骤（`USER_ONLY` 默认模式）：

1. 启动后端：`cd flow-engine-example && mvn -o spring-boot:run`（端口 8090）；
2. 启动前端：`cd flow-frontend && pnpm -F @flow-example/app-pc dev`（PC，代理 `/api` 到 8090）
   或 `pnpm -F @flow-example/app-mobile dev`（移动端，端口 3002）；
3. 用 `user1` / `123456` 登录 → 「待办中心」：**2 条待办同时出现**（「身份」列分别为「默认身份」和 `department1`），
   说明列表默认跨身份；
4. 切换操作身份（PC 为右下角「操作身份（演示）」卡片，移动端为待办页顶部「操作身份」横条）→ 页面自动刷新：
   **待办条数不变**，因为身份不影响可见范围；仅本次操作携带的身份变化；
5. 用 `department1` 身份去审批那条落在「默认身份」上的待办 → **可以办理**（`USER_ONLY` 只比人员）；
   办理后新记录的 `submitOperatorIdentity` 记录本次操作身份；
6. 想验证 #288 的严格隔离语义：配置 `codingapi.flow.identity.match-mode=STRICT`，查询时传
   `identityScope=LOCKED`，此时步骤 4 才会变成「只显示当前身份下的记录」，跨身份办理也会被拒绝
   （`state.operator.notMatch`）。

示例的 `User.identity` 是 `@Transient`（运行期身份，不落库），由 `FlowOperatorGateway#get(id, identity)` /
`findByIds(ids, identity)` 返回带身份的副本。真实项目把身份选项换成自己的组织模型即可。

### 5.3 常见疑问：为什么「审批人是 admin」却在自己的待办里找不到

> 默认 `USER_ONLY` + 跨身份查询下**不会再出现**这个问题，本节保留给 `STRICT` 模式与 `identityScope=LOCKED` 的场景。

发起流程时由发起人设定的审批人，目前**只带人员 id、身份为默认身份**（`OperatorKey.ofDefault`），
不会继承发起人当前的身份。于是会出现：

- 发起人 A 以 `department1` 身份发起，指定审批人 `admin`；
- 该待办落在 **`(admin, 默认身份)`**，而不是 `(admin, department1)`；
- 在 `STRICT` 模式或锁定身份的查询下，如果 `admin` 此时界面上停在 `department1`，就会看不到这条，
  看起来像「待办丢了」。

排查顺序：

1. 看记录行的「身份」列（或 `currentOperatorIdentity` 字段）确认待办实际归属的身份；
2. 去掉 `identityScope=LOCKED`（默认就是跨身份）或把当前身份切回**默认身份**再看待办；
3. 需要「审批人也带身份」的场景，请通过 `OperatorKey.of(operatorId, identity)` 写入分配数据，
   `OperatorLoadStrategy` 会按 `(人员id, 身份)` 批量回查。

> 前端接入建议：把当前**操作身份**常显在页面上（示例 PC 在右下角卡片、移动端在待办页顶部横条），
> 并且**只把身份参数注入流程引擎接口**（`flow-core` 的 `HttpClient.defaultQueryParamsPathPrefixes` 默认 `/api/`）。
> 注入到宿主自有接口会污染其查询参数解析，例如基于 `SearchRequest` 的列表接口会抛
> `Field operatorIdentity not found in class hierarchy`。

