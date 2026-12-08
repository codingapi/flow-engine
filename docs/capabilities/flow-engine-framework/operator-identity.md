# 多身份参与模型（Operator Identity）

> 模块：flow-engine-framework · 包：`com.codingapi.flow.operator` 及其调用方
> 前置：[模型设计三层法](../../conventions/design/model-design.md)
> 本文只回答「身份这件事在代码里由谁负责」；接入步骤、请求头、落库列、模式配置见 [集成说明](../../Integration/operator-identity.md)。

## 解决什么问题

一个人员可能同时隶属多个部门或身兼多个岗位，在不同事项上以不同身份参与流程。
引擎不建组织模型、不解释身份语义，只做四件事：**透传、存储、比较、留给脚本使用**。

身份取值是一个**不透明字符串**，`null` 与空串等价，均表示默认身份。
默认身份是普通取值，不改变单身份场景的判定与存储语义。

## 模型构成

包 `com.codingapi.flow.operator` 内为身份的全部模型；`OperatorManager` 与 `TodoMergeKey` 因分别承担「人员集合」与「待办合并键」职责，放在各自所属的包。

| 类型 | 位置 | 职责 | 公有入口 |
|---|---|---|---|
| `OperatorIdentity` | `operator` | 身份值对象（不可变），负责归一化与合法性校验 | `of(String)` / `of(IFlowOperator)`、`value()`、`isDefault()`、`validate()`、`same(OperatorIdentity)` |
| `OperatorKey` | `operator` | 参与人标识值对象 `(人员id, 身份)`，参与人概念的**唯一载体** | `of(long, String)`、`ofDefault(long)`、`of(IFlowOperator)`、`matches(OperatorKey, OperatorIdentityMatchMode)`、`identityEquals(String)`、`key()`、`key(OperatorIdentityMatchMode)` |
| `OperatorIdentityMatchMode` | `operator` | 匹配模式策略，自己回答「是否同一人」与「身份是否区分参与人」 | `match(OperatorKey, OperatorKey)`、`identityDistinguishes()`、`parse(String)` |
| `OperatorIdentityContext` | `operator` | 全局模式持有者（可变单例），把配置注入框架 | `getInstance()`、`use(mode)`、`matchMode()`、`matches(OperatorKey, OperatorKey)`、`sameOperator(IFlowOperator, IFlowOperator)` |
| `OperatorSelections` | `operator` | 操作人选择集合，收口「节点 → 参与人列表」并统一「带身份优先于仅 id」 | `of(...)`、`empty()`、`isEmpty()`、`hasSelection(String)`、`nodeIds()`、`of(String)` |
| `IFlowOperator` | `operator` | 流程参与用户，身份来源为 `getIdentity()`（default 方法，返回默认身份） | `getUserId()`、`getName()`、`isFlowManager()`、`forwardOperator(...)`、`getIdentity()` |
| `OperatorManager` | `manager` | 参与人集合，回答「这个人在不在这批人里」 | `new OperatorManager(List<IFlowOperator>)`、`match(IFlowOperator)`、`isEmpty()` |
| `TodoMergeKey` | `record` | 待办合并复合键（参与人 + 运行时 + 节点），键格式的唯一定义点 | `of(...)`、`value()` |
| `OperatorIdentityHeader` | `flow-engine-starter-api` 的 `api` 包 | 请求头契约与「头优先于 query」解析，属接入层 | `resolve(...)` 与三个头名常量 |
| `OperatorIdentityWarnLog` | `diagnostic` | 身份未透传时的告警去重输出 | `getInstance()`、`warnOnce(...)` |

## 两个唯一真源

身份体系只有两个必须集中的判断点，其余能力都建立在它们之上：

| 判断 | 唯一入口 | 禁止的替代写法 |
|---|---|---|
| 两个参与人是否为同一人 | `OperatorKey#matches(other, mode)` | `a.getUserId() == b.getUserId() && a.getIdentity().equals(b.getIdentity())` |
| 参与人键（缓存键 / Map 键 / 去重键） | `OperatorKey#key(mode)` | 自行 `id + 分隔符 + identity` |

待办合并键是**复合键**（参与人 + 运行时 + 节点），由 `TodoMergeKey#value()` 独立回答，不复用 `OperatorKey#key()`，但同样只允许一个定义点。

## 匹配模式

| 模式 | 判定 | 身份是否区分参与人 | 默认场景 |
|---|---|---|---|
| `STRICT` | 人员 + 身份都一致 | 是（键带身份后缀） | 只依赖 framework 时的默认值 |
| `USER_ONLY` | 只比人员 | 否（键不带后缀） | 通过 starter 接入时的默认值 |

模式是**策略**，不是分支条件：新增一种模式只需实现枚举常量，不得在使用方写 `if (mode == ...)`。

模式只能改变**判定**，不能改变**数据格式**。键格式（是否追加身份后缀）只允许在键模型内部依据 `identityDistinguishes()` 决定，业务类不得在方法体里读 `matchMode()` 后自己拼字符串。

## 设计约束

改动本模型或其调用方时必须满足以下四条：

1. **成对传递**：新增或修改的公开方法签名不得出现 `(long operatorId, String identity)`，一律传 `OperatorKey`。拆开传会让「一个人」在签名层面消失，调用方随时可能漏传身份。
2. **判定收口**：任何「这个人是不是那条记录上的人」的判断必须经过 `OperatorKey#matches`，或接受 `IFlowOperator` 的 `OperatorIdentityContext#sameOperator` 重载。
3. **键收口**：缓存键、Map 键、去重键只由 `OperatorKey#key(mode)` 产生；分隔符常量只允许一处声明；待办合并键只由 `TodoMergeKey#value()` 产生。
4. **分层**：身份解析属接入层（HTTP 头约定），不得放进领域包；告警去重属可观测性，放在 `diagnostic` 包。领域包不得感知 HTTP。

身份比较恒为**严格口径**的地方：`OperatorManager`、操作者线程缓存、网关缓存的键。它们解决的是「取到哪一个带身份的操作者实例」，与「谁有权办理」是两个问题，不受匹配模式放宽。

## 相关测试

| 测试类 | 覆盖 |
|---|---|
| `OperatorKeyTest` | 归一化、相等、`matches`、`key()` 格式 |
| `OperatorIdentityContextTest` | 模式切换与判定 |
| `OperatorSelectionsTest` | 「带身份优先于仅 id」的收口 |
| `TodoMergeKeyTest` | 合并键在两种模式下的格式 |
| `OperatorManagerTest` | 参与人集合匹配 |
| `OperatorIdentityWarnLogTest` | 告警去重归属实例 |

## 关联

- 接入与行为口径：[集成说明](../../Integration/operator-identity.md)
- 事务与脚本身份函数：[脚本集成](../../Integration/script-integration.md)
- 改写本模型的前置规范：[模型设计三层法](../../conventions/design/model-design.md)
