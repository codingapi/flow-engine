# 多身份语义契约（Operator Identity）

> 模块：domain · 范围：`com.codingapi.flow.operator` 及其全部调用方
> 前置：[模型设计三层法](../design/model-design.md)。本文只回答一件事：**「身份」这个语义，谁说了算。**

## 为什么单独立规矩

身份是参与人的第二维标识（#288）。它与普通字段的差别在四点：

1. **贯穿所有读写路径**：待办、已办、匹配、撤回、催办、减签、子流程重置；
2. **有默认值**：`null` 与空串都表示「默认身份」，必须与存量行为完全等价；
3. **有全局开关**：匹配模式（`STRICT` / `USER_ONLY`）改变「谁算同一个人」；
4. **参与持久化键**：待办合并键、缓存键、去重键都由 `(人员id, 身份)` 派生。

第 3、4 点叠加后产生一个结构性风险：**改一个配置项，会改变已落库数据的主键语义**。`FlowRecord#getTodoKey()` 的注释里已经承认这一点——切换模式后存量待办合并组一分为二，需要 `FlowTodoMigrateService` 重建。风险根源不是配置本身，而是「键怎么拼」没有唯一归属。

#297 的实际故障（能审批却不能撤回）就是同一个语义出现两个答案的直接后果：审批路径按 `(id, 身份)` 判，撤回路径按 `id` 判。

## 改造前的现状（记录用：一个语义，多处置实现）

### 参与人键（拼字符串）5 处，分隔符 4 份声明

| 位置 | 拼法 | 分隔符来源 |
|---|---|---|
| `OperatorKey#key()` | `operatorId + sep + identity` | 引用 `OperatorIdentity.KEY_SEPARATOR` = `#` |
| `FlowOperatorLocalThreadCache#cacheKey()` | `userId + sep + normalize(identity)` | 自己声明 `"\u0001"` |
| `OperatorIdentityGuard#check()` | `operatorId + sep + normalize(identity)` | 自己又声明一份 `"\u0001"` |
| `FlowContent#resolveCurrentNodeOperators()` | `id + "#" + normalize(identity)` | 引用 `KEY_SEPARATOR`，且 `USER_ONLY` 下改用裸 `id` |
| `FlowRecord#getTodoKey()` | `todoKey + "#" + identity` | 自己声明 `IDENTITY_KEY_SUFFIX` = `#` |

**4 份常量声明、2 种字符、2 处需要先读匹配模式再决定格式。**

### 「是否同一参与人」5 处入口

| 位置 | 判定方式 |
|---|---|
| `OperatorIdentity#same()` | 归一化后字符串相等（唯一实现） |
| `OperatorIdentityPolicy#matches()` | 先比 `id`，再按模式决定是否比身份 |
| `OperatorManager#getOperator()` | 内联 `id == id && same(...)` |
| `FlowOperatorLocalThreadCache#isIdentityMatched()` | 内联 `isDefault` 特判 + `same(...)` |
| `OperatorKey` record `equals` | 隐式依赖紧凑构造里的归一化 |

### 关键判断

这两张表不是「代码重复」这么轻的问题，而是**同一业务规则存在多个定义点**：

- 加一种匹配模式，要改 5 处中的 3 处（`Policy#matches`、`FlowRecord#getTodoKey`、`FlowContent`），漏一处就是半开状态；
- 改一次键格式，要同步 5 个类 + 1 个迁移服务；
- 想给「参与人键」加能力（带版本、可逆、可解析），没有挂载点。

按 [模型设计三层法](../design/model-design.md) 复盘这一族类：

- **职责**：名字承诺了不属于它们的事。`Policy` 承诺策略却在做全局配置；`Guard` 承诺守卫却只做告警去重；`OperatorIdentity` 承诺身份类型却是一堆静态函数。
- **抽象**：「参与人相等」与「参与人键」是两个变化频率相同的概念，各自都该独立成模型，现在却散落在使用者里。
- **实现**：身份以裸 `String` 在 359 处流转，所以每一处都要重复「归一化 + 比较 + 拼接」，也就必然长成静态函数集合。

**结论**：这一族类的病根不是「用了静态方法」，是**身份没有成为类型**。形态问题只是症状。

> 上述问题已在 `refactor/operator-identity` 分支按 P1~P5 处理完毕，落地结果见文末「落地记录」。

## 契约

### H1 参与人标识必须成对传递

新增或修改的公开方法签名，**不得**再出现 `(long operatorId, String identity)` 这种「把一个人拆成两个参数」的形式，必须传 `OperatorKey`。

理由：拆开传会让「一个人」这个整体在签名层面消失，调用方随时可能漏传身份，编译器不会拦。这正是 359 处裸 `String` 的成因。存量签名在 P1/P2 中逐步收敛，但不得在新增代码里扩大。

### H2 同一参与人的判定只有一个入口

```java
OperatorKey#matches(OperatorKey other, OperatorIdentityMatchMode mode)
```

任何「这个人是不是那条记录上的人」的判断，都必须经过它（或接受 `IFlowOperator` 的重载）。

**禁止**在业务代码里写 `a.getUserId() == b.getUserId() && OperatorIdentity.same(...)`。写入即缺陷，不需要讨论。

### H3 参与人键只有一个生成点

```java
OperatorKey#key()
```

缓存键、Map 键、去重键一律由它产生。**禁止**任何类自行 `a + 分隔符 + b`；分隔符常量只允许**一处声明**。当前 4 份声明（`#` × 2、`\u0001` × 2）在 P2 收敛为 1 份。

待办合并键是复合键（参与人 + 运行时 + 节点），由独立的键模型回答，不复用 `key()`，但同样只能有一个定义点。

### H4 匹配模式影响键时，必须经由键模型

匹配模式确实会改变存储键的语义：`USER_ONLY` 下同一人的两个身份必须合并成一条待办，`STRICT` 下必须分开。这是业务事实，不可能靠「禁止」消除。

因此本条的约束不是「不许影响」，而是**影响的方式必须唯一且集中**：

1. 键格式（含是否追加身份后缀）只允许在键模型内部决定，业务类不得在方法体里读 `matchMode()` 后自己拼字符串；
2. 键模型只接收一个布尔语义（`OperatorIdentityMatchMode#identityDistinguishes()`），不接收整个模式再自己分支；
3. 迁移服务必须复用同一个键模型，避免「拼法与迁移不同源」——历史上模式切换导致合并组一分为二、需要重建快照，根因就是这一点。

落地：`OperatorKey#key(mode)` 与 `TodoMergeKey#value()` 是两个键格式的唯一定义点。

### H5 命名即契约（本域）

| 名字 | 必须是什么 | 状态 |
|---|---|---|
| `OperatorIdentity` | 身份值对象（不可变，`of` 构造，`value()` 取值，`equals` 判等） | ✅ 已改造 |
| `OperatorKey` | 参与人标识值对象，承载 `matches` / `key(mode)` / `identityEquals` | ✅ 已改造 |
| `OperatorSelections` | 操作人选择集合，收口「带身份优先于仅 id」 | ✅ 新增 |
| `TodoMergeKey` | 待办合并键（复合键），键格式唯一定义点 | ✅ 新增 |
| `OperatorIdentityMatchMode` | 策略：自己回答 `match` 与 `identityDistinguishes` | ✅ 已改造 |
| `OperatorIdentityContext` | 全局配置持有（可变单例），原 `OperatorIdentityPolicy` | ✅ 已改造 |
| `OperatorManager` | 参与人集合，一个查询入口 `match(IFlowOperator)` | ✅ 已改造 |
| `OperatorIdentityHeader` | 请求头契约与「头优先于 query」解析，位于接入层 | ✅ 已移出 |
| `OperatorIdentityWarnLog` | 身份透传告警（可观测性），去重状态归属实例 | ✅ 已移出 |

### H6 分层：身份解析属接入层

`OperatorIdentity#pick(headerValue, parameterValue, parameterPresent)` 实现的是「请求头优先于 query」的 HTTP 约定，属接入层。放在 domain 包里，等于让领域模型知道 HTTP 头存在，违反「换掉 Web 框架业务模型零改动」。

P5 移到 `flow-engine-starter-api` 的 `com.codingapi.flow.api.OperatorIdentityHeader`，`OperatorIdentityHeaderTest` 随之迁移；查询侧复用同一份常量（`flow-engine-starter-query` 依赖 `flow-engine-starter-api`）。

## 判定流程（提交前四问）

1. **有没有新增 `(long id, String identity)` 签名？** 有 → 改传 `OperatorKey`。
2. **有没有自己判断「是不是同一个人」？** 有 → 改 `OperatorKey#matches`。
3. **有没有自己拼参与人键？** 有 → 改 `OperatorKey#key`。
4. **有没有在方法体里读匹配模式？** 有 → 这条规则应下沉进键或判定模型。

四问全否，才算符合本契约。

## 分批改造

原则：**先收敛语义（纯委托、行为零变化），再改结构，最后类型化。** 每批独立可回滚。

| 批次 | 范围 | 行为变化 | 验收 |
|---|---|---|---|
| **P0** ✅ | 本文档 + 索引 + `AGENTS.md` / `CLAUDE.md` 一条指向 | 无（零代码） | 文档评审通过 |
| **P1 相等收敛** ✅ | `OperatorKey` 增 `matches`；`Policy#matches`、`Policy#sameOperator`、`OperatorManager`、`FlowOperatorLocalThreadCache#isIdentityMatched` 全部委托；`OperatorManager` 去掉默认身份重载 | 无 | 32 个身份相关测试类断言零修改 |
| **P2 键收敛** ✅ | `OperatorKey#key()` 成为唯一参与人键生成点；cache / guard / `FlowContent` 改用它；分隔符常量收敛为 1 份；新增待办合并键模型，`FlowRecord#getTodoKey()` 委托它 | 无（键值逐个比对） | `FlowTodoKeyIdentityTest`、`FlowOperatorBulkIdentityTest`、`FlowRecordIdentityConvertorTest` 零修改 |
| **P3 模式策略化** ✅ | `OperatorIdentityMatchMode` 实现 `match`；`OperatorIdentityPolicy` → `OperatorIdentityContext`；`reset()` → `use(mode)` | 无（`use` 仅影响测试写法） | `OperatorIdentityPolicyTest` 改名适配 |
| **P4 对象化** ✅ | `OperatorScriptResultResolver`（#308）、`OperatorAssignmentService` 改构造注入 | 无 | 见 #308 的 7 条契约 |
| **P5 类型化** ✅ | `OperatorIdentity` → 值对象；`pick` 移接入层；`Guard` 移出领域包 | 公开 API 变更，需版本说明 | 全量测试 + 集成方迁移说明 |

**P1~P4 统一验收口径**：`./mvnw test` 全绿，且现有测试的**断言一行不改**。改断言等于改行为契约，必须单独说明理由。

## 禁止清单

- ❌ 新增静态工具类处理身份（回到 [模型设计三层法](../design/model-design.md) 的老问题）
- ❌ 业务类内联 `userId == ... && identity.equals(...)`
- ❌ 自行拼接参与人键
- ❌ 在方法体里读 `matchMode()` 决定数据格式
- ❌ 给 `OperatorManager` 补「默认身份」重载
- ❌ 为测试暴露 `reset()` 这类静态状态清理方法（应通过构造注入或显式作用域隔离）

## 关联

- 多身份引入 #288 · 参与人二元标识 #290 · 分配携带身份 #292 · 批量按身份回取 #293 · 身份透传告警 #294 · 匹配策略 #297 · 身份请求头 #301 · 脚本返回值多形态 #303
- #308 解析器对象化（P4）· #309 存量盘点（本契约覆盖其中 4 项）· #310 模型设计三层法

## 落地记录（P1~P5，`refactor/operator-identity`）

### 语义收敛

| 原来 | 现在 |
|---|---|
| 5 处拼参与人键、4 份分隔符声明 | `OperatorKey#key(mode)` 唯一定义，分隔符常量 1 份（U+0001） |
| 5 处判「是否同一人」 | `OperatorKey#matches(other, mode)` 唯一入口，`OperatorIdentityMatchMode` 是策略 |
| `FlowRecord#getTodoKey()` 手拼合并键 | `TodoMergeKey#value()` 唯一定义，`FlowRecord` 只决定「谁参与合并」 |
| 4 个服务各自 `if (!matches(...)) throw` | `FlowRecord#verifyOperator(OperatorKey)` |
| `FlowActionService` / `FlowCreateService` 各自 if-else 二选一 | `OperatorSelections` 收口「带身份优先」 |
| `FlowContent` 判断模式后拼去重键 | `OperatorKey#key(mode)` |

### API 变更（集成方需注意）

| 变更 | 影响 |
|---|---|
| `OperatorIdentity` 由静态工具类改为值对象 | `normalize(x)` → `of(x).value()`；`isDefault(x)` → `of(x).isDefault()`；`same(a,b)` → `of(a).equals(of(b))`；`validate(x)` → `of(x).validate().value()`；`DEFAULT` 取字符串用 `DEFAULT.value()` |
| `OperatorIdentityPolicy` → `OperatorIdentityContext` | `setMatchMode(m)` → `getInstance().use(m)`；`matchMode()` → `getInstance().matchMode()`；`reset()` 删除（测试用 `use(STRICT)`） |
| `OperatorIdentityGuard` → `diagnostic.OperatorIdentityWarnLog` | `check(...)` → `getInstance().warnOnce(...)`；去重状态归属实例，测试用 `new` 隔离 |
| `OperatorIdentity.pick` → `api.OperatorIdentityHeader.resolve` | 仅接入层使用；`OPERATOR_IDENTITY` / `IDENTITY_SCOPE` / `LOCK_IDENTITY` 常量随之迁移 |
| `OperatorScriptResultResolver.resolve(holder, result, type)` | `new OperatorScriptResultResolver(holder, type).resolve(result)` |
| `OperatorAssignmentService.validateAndSave*` | `new OperatorAssignmentService(session).assign(processId, selections)` |
| `OperatorManager.getOperator(long[, String])` | `match(IFlowOperator)`（配置匹配固定严格口径，不随运行时模式放宽） |

### 验收

- `./mvnw test` 全绿：framework 545、infra 8、api 7、starter 10、example 7，合计 577
- 现有身份相关测试的断言未因行为变化而修改；仅因 API 形态变化改了调用形式
- 新增测试：`OperatorKeyTest`、`OperatorManagerTest`、`TodoMergeKeyTest`、`OperatorIdentityContextTest`、`OperatorScriptElementTest`、`OperatorSelectionsTest`、`OperatorIdentityWarnLogTest`

### 未做（需单独版本窗口）

`OperatorIdentity` 值对象已在位，但 `OperatorKey` 内部仍以 `String` 存身份（`identity()` 返回 `String`）。
把 `OperatorKey` 的字段改为 `OperatorIdentity` 属公开签名变更，影响约百处调用，按 H1 的渐进策略留待后续版本。
