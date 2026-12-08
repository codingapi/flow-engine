# 多身份参与

> 面向业务项目的集成说明：如何把「同一个人的不同身份」传给流程引擎，以及引擎在存储、查询、判权与脚本中如何使用这个标识。

## 1. 概念与边界

一个人员可能同时隶属多个部门或身兼多个岗位，在不同事项上以不同身份参与流程。引擎**不建组织模型、不解释身份语义**，只做四件事：

- 透传：把业务方声明的身份带到会话与脚本；
- 存储：在流程记录上保存各环节的身份标识；
- 比较：判断两个参与人是否为同一个「人员 + 身份」；
- 留痕：把办理人及其身份写入记录，供查询与展示。

身份是**不透明字符串**，`null` 与空串等价，均表示**默认身份**（`OperatorIdentity.DEFAULT`，值为 `""`）。身份不改变流程定义，也不决定用户体系中的权限；它只回答「这次操作以什么身份发生」。

## 2. 数据模型

包 `com.codingapi.flow.operator` 中的两个值对象是身份体系的唯一模型：

| 类型 | 职责 | 关键入口 |
|---|---|---|
| `OperatorIdentity` | 身份值对象；负责归一化、长度与字符校验 | `of(String)`、`of(IFlowOperator)`、`value()`、`isDefault()`、`validate()`、`same(...)` |
| `OperatorKey` | 参与人标识 `(人员id, 身份)`；参与人概念的唯一边界 | `of(long, String)`、`ofDefault(long)`、`of(IFlowOperator)`、`matches(other, mode)`、`key()`、`key(mode)` |

约束：

- 身份最大长度 64；不接受 `#` 与控制字符；
- 同一人员的两个身份是**两项参与人**，去重与合并必须按 `OperatorKey` 进行；
- 参与人键（缓存键、Map 键、去重键）只允许由 `OperatorKey#key()` / `OperatorKey#key(mode)` 生成，禁止自行拼接 `id + 分隔符 + identity`；
- 「是否同一参与人」只允许调用 `OperatorKey#matches(other, mode)`，禁止内联 `id` / `identity` 比较。

## 3. 下游接入

### 3.1 `IFlowOperator#getIdentity()`

业务系统的用户实体（或 DTO）实现 `IFlowOperator` 时，按需覆盖身份：

```java
public interface IFlowOperator extends IUser {
    long getUserId();
    String getName();
    boolean isFlowManager();
    IFlowOperator forwardOperator(GroovyScriptRequest request);

    /** 身份标识，空串表示默认身份 */
    default String getIdentity() {
        return OperatorIdentity.DEFAULT.value();
    }
}
```

- 单身份业务不需要覆盖，引擎按默认身份处理；
- 同一人员多身份时，`getIdentity()` 返回当前参与身份；
- 引擎只读取该方法，不读取任何附加属性。

### 3.2 `FlowOperatorGateway`

`FlowOperatorGateway` 是引擎访问用户体系的唯一入口，必须以 Spring Bean 提供：

```java
public interface FlowOperatorGateway {
    IFlowOperator get(OperatorKey key);
    List<IFlowOperator> findByKeys(List<OperatorKey> keys);
}
```

- `get(OperatorKey)` 返回身份匹配的操作者实例；
- `findByKeys(List<OperatorKey>)` 支持同一人员多个身份，返回顺序与入参一致；
- `get(long)` / `findByIds(List<Long>)` 是默认身份的便捷重载，内部转换为 `OperatorKey.ofDefault(...)`；
- 引擎在 `GatewayContext` 中做线程级缓存，缓存键由 `OperatorKey#key()` 生成，**含身份**。

接入后由 starter 的 `GatewayContextRegister` 自动注入 `GatewayContext`，业务代码无需手动注册。

### 3.3 脚本绑定

脚本通过 `$bind` 读取身份相关对象：

```groovy
$bind.getOperatorById(userId)                    // 默认身份
$bind.getOperatorByIdentity(userId, identity)    // 指定身份回查
$bind.getOperatorKey(userId, identity)           // 只构造 OperatorKey，不回查
$bind.findOperatorsByIds([1L, 2L, 3L])           // 批量默认身份
```

`GroovyScriptRequest` 暴露：

```groovy
request.getCreatedOperatorKey() / getCurrentOperatorKey() / getSubmitOperatorKey()
request.getCreatedOperatorIdentity() / getCurrentOperatorIdentity() / getSubmitOperatorIdentity()
```

脚本上下文中的身份直接来自当前会话与对应操作者对象，不会在引擎内部做额外解释。

### 3.4 取人脚本返回形态

`OperatorLoadScript` / `ErrorTriggerScript` 的返回值由 `OperatorScriptResultResolver` 统一解析，支持三种形态，并允许在同一列表中混用：

| 形态 | 示例 | 身份来源 | 是否回查 |
|---|---|---|---|
| `List<Long>` | `return [1, 2]` | 默认身份 | 是（按默认身份批量） |
| `List<OperatorKey>` | `return [request.getCreatedOperatorKey()]` | `OperatorKey.identity()` | 是（按身份批量） |
| `List<IFlowOperator>` | `return [$bind.getOperatorByIdentity(2, 'department1')]` | 对象自带 `getIdentity()` | 否，直接采用 |

约定：

- 顶层可返回单值，按单元素处理；
- 非正数人员 id 会被跳过，不抛异常；
- 其他非法元素抛 `FlowValidationException`，消息包含脚本类型、元素类型与内容。

### 3.5 默认取人脚本

新建节点的默认取人脚本为：

```groovy
def run(request){
    return [request.getCreatedOperatorKey()]
}
```

创建者以**发起时的身份**参与流程。需要其他身份时，在脚本中显式返回 `OperatorKey` 或 `IFlowOperator`。

## 4. 请求与查询

### 4.1 命令侧：本次操作身份

REST 命令接口通过请求头声明当前身份：

| 请求头 | 说明 |
|---|---|
| `X-Operator-Identity` | 当前操作身份；空串表示显式默认身份 |

解析顺序：

1. 请求头 `X-Operator-Identity`；
2. 请求参数 `operatorIdentity`（兼容旧前端与 curl 直连）；
3. 未携带时取当前登录操作者自身的身份；
4. 显式传 `operatorId` 覆盖人员时，身份归默认身份，避免人员与身份错配。

非法值（超长、含 `#`、含控制字符）在入口即被拒绝。

命令接口中的 `operatorIdentity` 决定：

- 记录上的 `create_operator_identity` / `submit_operator_identity`；
- 脚本上下文中的当前身份；
- 权限判定与待办合并键中的身份部分。

### 4.2 查询侧：身份范围

查询接口同样支持身份请求头：

| 请求头 | 取值 | 默认 | 说明 |
|---|---|---|---|
| `X-Operator-Identity` | 任意合法身份 | 登录用户身份 | 身份上下文，不隐式改变返回范围 |
| `X-Identity-Scope` | `ALL` / `LOCKED` | `ALL` | `ALL` 只按人员过滤；`LOCKED` 追加身份过滤 |
| `X-Lock-Identity` | `true` / `false` | `false` | 等价写法；`X-Identity-Scope` 存在时以它为准 |

请求参数 `identityScope` / `lockIdentity` 作为兼容入口保留，请求头优先。

- `ALL`：同一人员的全部身份记录都返回；
- `LOCKED`：按 `coalesce(identity, '') = :identity` 过滤，仅返回指定身份的记录；
- 非法 `identityScope` 直接报参数错误，避免拼写错误静默放宽范围。

## 5. 落库与判定

### 5.1 流程记录身份列

`t_flow_record` 保存以下身份列：

| 列 | 含义 |
|---|---|
| `create_operator_identity` | 创建者身份 |
| `submit_operator_identity` | 提交人身份 |
| `current_operator_identity` | 待办归属人身份（办结后保留） |
| `forward_operator_identity` | 转交人身份 |
| `interfered_operator_identity` | 被干预身份 |
| `handle_operator_identity` | 实际办理人身份（办结动作写入） |

`handle_operator_id` / `handle_operator_name` / `handle_operator_identity` 与 `current_operator_*` 并存、互不覆盖：前者记录「谁以什么身份办理了这条记录」，后者仍表示待办归属。

`t_flow_todo_record` 同步保存 `create_operator_identity` / `submit_operator_identity` / `current_operator_identity` 三组身份，供列表查询与合并键使用。

### 5.2 待办合并键

`TodoMergeKey` 由「参与人 + 运行时 + 节点」组成，键格式的唯一定义点在 `TodoMergeKey#value()`：

| 模式 | 默认身份 | 非默认身份 |
|---|---|---|
| `USER_ONLY` | `{operatorId}-{workRuntimeId}-{nodeId}` | 同左（身份不参与合并） |
| `STRICT` | `{operatorId}-{workRuntimeId}-{nodeId}` | `{operatorId}#{identity}-{workRuntimeId}-{nodeId}` |

默认身份保持无后缀格式，保证当前数据与既有待办不断裂。

### 5.3 权限判定

「当前用户能否办理 / 撤回 / 催办 / 减签某条记录」统一由 `OperatorIdentityContext` 判定，判定规则落在 `OperatorKey#matches(other, mode)`：

- `STRICT`：人员与身份都一致才视为同一参与人；
- `USER_ONLY`：只比较人员 id，身份仅用于留痕与脚本分支。

`OperatorIdentityContext` 只持有匹配模式，不提供第二套判定逻辑。

### 5.4 人员分配

`t_flow_operator_assignment` 无需新增身份列：身份编码在 `operatorIds` JSON 内。

| 场景 | JSON 形态 |
|---|---|
| 全部为默认身份 | `[1,2,3]` |
| 存在非默认身份 | `[{"operatorId":2,"identity":"department1"}]` |

读取端同时兼容两种格式。分配写入遵循：

- `operatorSelectOperators` 优先于 `operatorSelectMap`；
- 两者都不传则不落分配关系；
- 同一人员的两个身份不合并；完全相同的 `(人员id, 身份)` 去重。

## 6. 匹配模式配置

| 模式 | 判定 | 身份是否区分参与人 | 默认场景 |
|---|---|---|---|
| `USER_ONLY` | 只比较人员 | 否 | 通过 starter 接入 |
| `STRICT` | 人员 + 身份 | 是 | 只依赖 framework |

配置项：

```properties
codingapi.flow.identity.match-mode=USER_ONLY
```

- 启动时写入 `OperatorIdentityContext`，不支持热切换；
- 模式只改变**判定**与**合并键格式**，不改变落库字段与请求契约；
- 切换模式后，同一人员不同身份的历史待办可能被划分到不同合并组，这是身份语义变化的直接结果。

## 7. 当前数据口径

- 身份为 `NULL` 或空串的记录按默认身份读取，不需要回填；
- 分配 JSON 中仅人员 id 的旧格式按默认身份读取；
- 已办列表展示「谁以什么身份办理」时优先取 `handleOperator*`；该字段为空的记录回退到 `currentOperator*`；
- 既有流程定义中的脚本如果返回 `Long`，行为不变，仍落默认身份；需要身份时改为返回 `OperatorKey`；
- 身份相关 DDL 见 [sql/0.3.0-operator-identity.sql](./sql/0.3.0-operator-identity.sql)。

## 8. 行为示例

业务方用户 1001 在「部门A」与「部门B」两个身份下都可能审批：

1. 用户实体 `getIdentity()` 返回 `departmentA` / `departmentB`；
2. 网关按 `OperatorKey(1001, "departmentA")` 返回对应实例；
3. 命令请求携带 `X-Operator-Identity: departmentA`；
4. 记录落库 `current_operator_identity=departmentA`；
5. `USER_ONLY` 下待办按人合并，`STRICT` 下两个身份各自产生待办；
6. 已办展示 `handle_operator_name` + `handle_operator_identity`。
