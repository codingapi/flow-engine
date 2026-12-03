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

## 现状：一个语义，多处置实现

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

### H4 匹配模式只能改变判定，不能改变存储键格式

匹配模式是**运行时配置**，不得直接参与持久化键的构造。

当前 `FlowRecord#getTodoKey()` 与 `FlowContent` 都在方法体里读 `matchMode()` 并切换键格式——等于「重启改配置，历史数据的待办合并语义就变了」，而且不可逆。P2 的处置：

1. 把「键是否含身份」下沉到键模型内部，作为一条显式规则（默认身份不加后缀，保证存量键不断裂）；
2. 业务类不再自己判断模式；
3. 迁移服务复用同一个键模型，避免「拼法与迁移不同源」。

### H5 命名即契约（本域）

| 名字 | 必须是什么 | 当前状态 |
|---|---|---|
| `OperatorIdentity` | 身份值对象（不可变，`of` 构造，`equals` 判等） | 名不副实：静态工具类 + 常量集合（P5） |
| `OperatorKey` | 参与人标识值对象，承载 `matches` 与 `key` | 形态对，能力缺（P1/P2） |
| `OperatorIdentityMatchMode` | 策略：自己回答 `match` | 名不副实：被外部 `if` 判断的枚举（P3） |
| `OperatorIdentityContext` | 全局配置持有（可变单例） | 名称错位：现在叫 `OperatorIdentityPolicy`（P3） |
| `OperatorManager` | 参与人集合，一个查找入口 | 有默认身份重载，入口未收敛（P1） |
| `OperatorIdentityGuard` | —— | 名不副实：告警去重属可观测性，不属领域（P5 移出） |

### H6 分层：身份解析属接入层

`OperatorIdentity#pick(headerValue, parameterValue, parameterPresent)` 实现的是「请求头优先于 query」的 HTTP 约定，属接入层。放在 domain 包里，等于让领域模型知道 HTTP 头存在，违反「换掉 Web 框架业务模型零改动」。

P5 移到 `flow-engine-starter-api`，`OperatorIdentityTest` / `OperatorIdentityHeaderResolveTest` 随之迁移。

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
| **P0**（本次） | 本文档 + 索引 + `AGENTS.md` / `CLAUDE.md` 一条指向 | 无（零代码） | 文档评审通过 |
| **P1 相等收敛** | `OperatorKey` 增 `matches`；`Policy#matches`、`Policy#sameOperator`、`OperatorManager`、`FlowOperatorLocalThreadCache#isIdentityMatched` 全部委托；`OperatorManager` 去掉默认身份重载 | 无 | 32 个身份相关测试类断言零修改 |
| **P2 键收敛** | `OperatorKey#key()` 成为唯一参与人键生成点；cache / guard / `FlowContent` 改用它；分隔符常量收敛为 1 份；新增待办合并键模型，`FlowRecord#getTodoKey()` 委托它 | 无（键值逐个比对） | `FlowTodoKeyIdentityTest`、`FlowOperatorBulkIdentityTest`、`FlowRecordIdentityConvertorTest` 零修改 |
| **P3 模式策略化** | `OperatorIdentityMatchMode` 实现 `match`；`OperatorIdentityPolicy` → `OperatorIdentityContext`；`reset()` → `use(mode)` | 无（`use` 仅影响测试写法） | `OperatorIdentityPolicyTest` 改名适配 |
| **P4 对象化** | `OperatorScriptResultResolver`（#308）、`OperatorAssignmentService` 改构造注入 | 无 | 见 #308 的 7 条契约 |
| **P5 类型化** | `OperatorIdentity` → 值对象；`pick` 移接入层；`Guard` 移出领域包 | 公开 API 变更，需版本说明 | 全量测试 + 集成方迁移说明 |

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
