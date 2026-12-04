---
name: design/model-design
module: design
description: 模型设计三层法 — 职责 → 抽象 → 实现；垂直按 DDD 分层（业务/数据/技术），水平按包/类/方法递归；以易维护与可验证为验收
status: 已实现
scope: 通用
source: 项目自有
---

## 为什么要有这套约束

一个有生命力的软件，成本不在写，在**持续维护**。而持续维护只靠两套机制撑着：

**一、可验证性 —— 先对，再好**

所有代码先是对的，然后再追求好的；反过来不成立。架构再漂亮，业务算错了就是负资产。这是 TDD 的机制依据：先写失败用例（证明问题存在），再写实现（证明问题解决），最后才谈结构。

**二、易维护性 —— 读得懂 + 改得小**

- **读得懂**：调用方只读一个方法签名就能用对，不需要通读整个类；
- **改得小**：新增能力时**加代码**，而不是**改老代码**（开闭原则）。

两者的关系不是并列：**可验证性是底线，易维护性是上限。** 冲突时先保正确性——没有用例守护的「漂亮重构」，是在拿线上功能赌审美。

三层设计正好各服务一个目标，这也是为什么顺序不能颠倒：

| 设计层 | 服务的目标 | 失效时的症状 |
|---|---|---|
| 职责 | 读得懂 | 类名说不清它干什么，看代码要读到最后一行 |
| 抽象 | 改得小 | 每加一种情况都改主流程，回归面积越来越大 |
| 实现与命名 | 可验证 | 依赖无法替换，测一个分支要起整套环境 |

第三条最容易被忽略：**能不能测，往往不是测试写得好不好，而是依赖有没有被注入。** 静态工具类把依赖藏在参数甚至方法体里，测试就只能构造整个世界。

顺序反过来——先想好「这里用个策略模式」再去找职责——只会得到为了模式而模式的空壳。

## 两个正交维度

模型设计的定位是二维的，缺任何一维都定不准一个类：

```
            垂直：DDD 分层（谁不许碰谁）
                     业务 Domain
                     数据 Repository
                     技术细节 Infrastructure
                          ▲
                          │  每一格内部，都按「职责 → 抽象 → 实现」三步走
                          │
  水平：尺度 包 ──────────┼────────── 类 ────────── 方法
```

### 垂直：业务 / 数据 / 技术细节

DDD 的核心不是聚合根、不是值对象，是**分层**：把业务、数据、技术细节分开，各自只对自己负责。业务整合完全通过模型完成，数据是 Repository 的事，技术细节落在 infrastructure。

| 层 | 职责 | 本仓库对应 | 禁止 |
|---|---|---|---|
| 业务（Domain） | 业务规则与状态流转，纯模型 | `node` `action` `strategy` `workflow` `record` `operator` `form` `service`（编排）`event` | JPA 注解、SQL、HTTP、脚本引擎调用 |
| 数据（Repository） | 领域对象的持久化与查询 | `repository`（接口）+ `flow-engine-starter-infra`（JPA 实现、Convertor） | 承载业务判断 |
| 技术细节（Infrastructure） | 框架接入、序列化、脚本运行时、REST | `flow-engine-starter`（自动配置）、`starter-api`、`starter-query`、`script/runtime`、`javscript` | 被 Domain 反向依赖 |

判据：**换掉一个技术选型（ORM、脚本引擎、Web 框架），业务模型应当零改动。** 做不到，说明某一层已经把另一层焊死了。

### 三处已知渗透（登记，不要求立刻改）

1. **`IRepositoryHolder` 一个端口暴露了四种角色**：`XxxRepository`（数据）、`FlowService` / `FlowRecordService` / `WorkflowService`（业务编排）、`FlowOperatorGateway`（外部能力）、`createDelayTriggerService(...)`（工厂方法）。调用方从类型上已经看不出自己站在哪一层——这和「工具类返回值没有归属」是同一个病：**端口没有层**。

2. ~~**`flow-engine-framework` 直接依赖 `springboot-starter-script`（Groovy 运行时）。**~~ **已由 #316 解决**：主源码删除该依赖，改由 `IScriptExecutor` / `IScriptResolver` / `IScriptEditor` 三个端口承接，Groovy 实现留在 `infra-groovy`；`springboot-starter-script` 仅保留 test scope 供集成测试使用，`FrameworkScriptDependencyTest` 守护主源码零引用。

3. **`WorkflowService.importWorkflow` 调 `Base64Utils.toJson(body)` 做 base64 + `data:` 前缀剥离。** 上传格式属于接入层，却出现在业务服务里；而 `Base64Utils` 这个名字承诺「Base64 编解码」，方法却叫 `toJson` 且只做解码，返回的其实是原始文本——名字、方法名、实际职责三者都不一致。它的异常分支 `base64.substring(0, 30)` 在长度不足 30 时还会抛 `StringIndexOutOfBoundsException`，因为这段代码没有测试守护。

这三处不是「架构错了」，是历史包袱。规范的作用是：**新增代码不得再加深渗透**，存量按 #309 的节奏处理。

## 第一层：职责

### 一句话职责

能用一句**不含「和」**的话说清楚。说不清，说明职责还没定，此时不该开始写代码。

`OperatorScriptResultResolver` 内部有五个步骤（归一化、类型判定、id 校验、分组回查、按序还原），但它只有一个职责：**把脚本返回值解析为参与人列表**。步骤多不等于职责多；职责多才叫职责多。

### 职责的三条边界

1. **谁能调用它**（可见性）——`public` 就是一份对外契约，改签名等于改契约；
2. **它能调用谁**（依赖方向）——依赖必须单向。`FlowSession` 调 `OperatorLoadScript`，`OperatorLoadScript` 就不能反向读 `FlowSession` 的私有状态；
3. **它产出什么，归谁**（返回值归属）——这是静态工具类的死穴：返回值放哪都行，所以谁都不对它负责。

第 3 条是「工具类责任漂移」的根因。`OperatorScriptResultResolver.resolve(...)` 返回的 `List<IFlowOperator>`，从签名上看不出属于谁；一旦改成对象，返回值天然挂在这个对象的一次完整动作上。

### 职责 ≠ 功能清单

反例（现存）：

```java
public class OperatorAssignmentService {
    private OperatorAssignmentService() { }

    public static boolean hasAssignment(FlowSession session, String nodeId) { ... }
    public static ... // 另外两个方法与 hasAssignment 互不相关
}
```

它没有状态、没有依赖，三个方法彼此无关。这不是一个模型，是一个函数集合借用了「Service」的名字。它真实需要的职责只是「判断某节点是否已分配操作人」——一个方法、一个对象，其余归回调用方或 `FlowSession`。

硬判据：**把类里所有公有方法排成一列，如果它们共享的只有包名，那它们不是一个类的职责。**

### 命名必须能反推职责

名字是调用方看到的第一份文档，也是唯一一定会被读到的文档：

- `XxxService` 承诺：有业务语义、有协作依赖、可被编排；
- `XxxPolicy` 承诺：只做判定，不持有状态；
- `XxxGateway` 承诺：外部系统边界，可能失败；
- `XxxContext` 承诺：进程内唯一状态；
- `XxxRepository` 承诺：只做存取。

名字与实际不符，后续所有人都会按名字用错，而且没有人会去读实现来纠正。`OperatorIdentityPolicy` 同时是全局配置持有者（`private static volatile matchMode`）和判定逻辑，`Policy` 这个后缀掩盖了它是单例状态；`Base64Utils` 则把一个上传格式的解码伪装成了通用编解码工具。

## 第二层：抽象

### 三个提问

1. **共性**：这段行为在本工程里还有谁需要？
2. **差异**：变的是什么，不变的是什么？
3. **层次**：这个对象和它的协作者，在同一个抽象层级上吗？

### 共性：什么时候该提炼

不是「有两处相似就抽」，那是过早抽象。触发条件只有两条：

- 同一个概念被 ≥2 个协作者以**相同语义**需要。例：「脚本返回值 → 参与人」被取人脚本、异常脚本、上一节点取人、分配回查四处需要，且语义完全一致 → 必须提炼成唯一模型，否则会出现四份各自演化的实现（本仓库历史上确实演化了三份）。
- 或者它是某条业务规则的**唯一定义点**。例：身份匹配策略。即使只有一处调用，也需要一个地方回答「什么算同一个人」，否则今天在审批里放宽、明天在撤回里收紧，就会出现「能审批但不能撤回」的半开状态。

判断口径：**复用不是目的，唯一真源才是。**

### 差异：抽象点落在「变化频率相同」处

Parnas 的信息隐藏原则：模块边界应该沿着「可能变化的方向」切。

取人脚本返回值这个例子：

| 部分 | 变化频率 | 归属 |
|---|---|---|
| 脚本返回形态（Long / OperatorKey / IFlowOperator，未来可能再加） | 高 | 下沉为元素类型（`Direct` / `Pending`） |
| 解析骨架（归一化 → 逐元素 → 批量回查 → 按序还原） | 低 | 留在主流程 |

把两者塞进同一个 `resolve()` 的后果是可量化的：新增一种返回形态，要改主流程、要重新回归全部 12 个用例。拆开之后，新增形态 = 新增一个元素类型，主流程不动。

判据：**会变的部分和不变的部分放在同一个类里，等于让不变的部分陪着变的部分一起回归。**

### 开闭原则：抽象的验收形式

「改得小」不是感觉，可以数出来：

- **合格**：新增一种能力，改动 = 新增 1 个文件（或 1 个实现类），老流程零改动；
- **不合格**：新增一种能力，要改 `resolve()` / `process()` 里的 `if` 链或 `switch` 分支。

正例：新增加签动作 = 新增一个 `Action` 子类，`ActionManager` 只做登记；新增一种脚本返回形态 = 新增元素类型，主流程不动。

反例：`resolve()` 里那条 5 分支的 `instanceof` 链——每加一种形态都必须改主流程（#308 要修的就是这个）。

**抽象的目的，是让「新增」落在新类型上，而不是落在老方法的 `if` 里。**

### 抽象层级不能混

跨层调用只能向下，不能向上：

```
Workflow（流程定义）
  └── IFlowNode（节点）
        └── NodeStrategy（节点行为）
              └── Action（动作）
```

混层的典型症状：**方法参数里出现比自己高一层或低一层的对象，而只是为了取一个字段。**

- 节点级对象持有 `Workflow` 并自己遍历节点 → 该在 Workflow 层提供能力；
- `Workflow` 里出现「单个节点某个审批人的解析细节」 → 该在节点层。

这类代码通常能跑，但一旦上层结构变化，下层全部要跟着改。

### 抽象不足与过度

| | 症状 | 后果 |
|---|---|---|
| 不足 | 每种差异一个 `if (x instanceof ...)` + `continue`，新增形态改主流程 | 主流程越来越长，回归成本线性上升 |
| 过度 | 为一种差异建一套继承；只有一个实现的接口；`XxxFactory` 只 `new` 一个类 | 读代码要跳五层才看到一行有效逻辑 |

判据：**抽象的数量应该等于「真正独立变化的原因」的数量。** 多一个是负担，少一个是耦合。

## 第三层：实现方式与使用方式

### 使用方式决定类的能力

调用方怎么用它，决定它应该长成什么样。这不是「选个模式显得专业」，而是把使用契约固化下来：

| 调用方的需要 | 形态 | 命名 | 本仓库实例 |
|---|---|---|---|
| 带着上下文做一次转换 | 对象，构造注入 | `XxxResolver` / `Parser` / `Loader` | `OperatorLoadScript` |
| 按 key 切换不同实现 | 策略 + 注册表 | `XxxStrategy` | `RevokeStrategy`、`OperatorLoadStrategy` |
| 只关心对象怎么创建 | 工厂 / 构建者 | `XxxFactory` / `XxxBuilder` | `NodeFactory`、`ActionBuilder` |
| 全局唯一状态 | 单例 | `XxxContext` / `Cache` / `Registry` | `RepositoryHolderContext` |
| 已发生事实的通告 | 事件 | `XxxEvent` + `EventPusher` | `FlowRecordSaveEvent` |
| 外部系统能力（可能失败） | 网关 | `XxxGateway` | `FlowOperatorGateway` |
| 数据存取 | 仓储 | `XxxRepository` | `FlowRecordRepository` |
| 业务编排入口 | 服务 | `FlowXxxService` | `FlowActionService` |

### 命名即契约

模式选定后，命名必须体现模式。理由是可读性，但收益比可读性更大：**命名是对使用者的用法约束。**

- `Repository` —— 只做存取。里面出现业务判断，就是职责错位，而不是「顺手封一下」；
- `Gateway` —— 外部边界，允许失败。调用方看到这个名字就该处理异常，而不是假设它一定返回；
- `Event` —— 已发生的事实，不可变，不承载「希望别人做什么」；
- `Service` —— 业务编排，必须有依赖。**出现空私有构造 + `public static`，直接判为缺陷**；
- `Context` —— 进程内单例状态，非线程安全要在注释里说明。

### 模式是拆分的依据

一个类里同时出现多种模式的痕迹——既是策略实现、又做缓存、又提供静态创建入口——至少是三个模型。

反过来也成立：**模式选不出来，通常不是「这个类还不需要设计」，而是职责没拆开。**

现存错配：

| 类 | 名字承诺 | 实际职责 | 修法 |
|---|---|---|---|
| `OperatorAssignmentService` | 业务服务 | 3 个互不相关的静态方法 | 收为 1 个判定方法，挂到 `FlowSession` 或独立对象 |
| `OperatorIdentityPolicy` | 只做判定 | 6 个静态方法 + 全局可变配置 | 拆 `...PolicyContext`（配置）+ 判定对象 |
| `OperatorIdentityGuard` | 运行期检查 | 静态去重缓存 + 告警 | 缓存归 Context，检查归对象 |
| `OperatorScriptResultResolver` | 解析器 | 静态工具类（4 个重载） | 构造注入对象 + 元素类型（#308） |
| `Base64Utils` | Base64 编解码 | 上传格式解码（`data:` 前缀剥离） | 移到接入层，改名为上传格式解析器 |

## 水平：职责的尺度递归

模型不止是类，也是包；不止是包，也是方法。**单一职责是同一条规则在不同尺度上的应用，不是三套规则。**

| 尺度 | 问什么 | 不合格信号 |
|---|---|---|
| 包 | 这个包因为什么而变？ | 两个包的类总因同一需求一起改（该合并）；一个包里两组类从不一起改（该拆） |
| 类 | 这个类因为什么而变？ | 类注释里出现「以及」「同时」「顺便」 |
| 方法 | 这个方法做几步？ | 超过 40 行、有注释分区（`// 1. xxx`）、有 `instanceof` 链、参数超过 4 个 |

评审时追问一句：**这一层的职责，和上一层的职责，是不是同一个粒度？**

粒度错位的典型：Controller 里写业务规则（该在 Service）、Service 里拼查询条件（该在 Repository）、Repository 里抛业务异常（该在 Service）。这三种代码都能编译通过、也都能跑，但每一处都让边界变得不可信。

## 代码形态：对象优先

前三层定完之后，形态是自然结果。以下四条是第三层的落地约束。

1. **有上下文的行为，必须落在对象上。**
   需要仓储、会话、配置、脚本类型、当前操作者等「跨调用稳定」的数据，用构造注入变成字段；不要每次调用再传一遍。

2. **一个对象一个公有入口。**
   公有方法的数量 = 调用方必须做的选择次数。出现多个近义重载，说明入参没有归位：能靠构造注入消灭的，消灭掉；消灭不了的，拆成两个类。

3. **依赖不进方法签名。**
   构造函数注入过的依赖，不得再出现在方法参数中。方法参数只放「每次调用真正会变」的入参。

4. **静态方法只用于两类场景。**
   - 无状态纯计算：`Math.max`、`isNumeric(String)`
   - 类型自身的语义：`OperatorKey.of(...)`、`OperatorIdentity.of(...)`

   凡是要读外部状态、要回查、要抛业务异常的，都不属于这两类。

### 改造前 / 改造后

```java
// 前：静态工具类，4 个重载，上下文靠参数传
public final class OperatorScriptResultResolver {
    private OperatorScriptResultResolver() { }
    public static List<IFlowOperator> resolve(FlowSession session, Object result) { ... }
    public static List<IFlowOperator> resolve(FlowSession session, Object result, String scriptType) { ... }
    public static List<IFlowOperator> resolve(IRepositoryHolder holder, Object result) { ... }
    public static List<IFlowOperator> resolve(IRepositoryHolder holder, Object result, String scriptType) { ... }
}
```

```java
// 后：对象，上下文进字段，一个公有入口
public class OperatorScriptResultResolver {

    private final IRepositoryHolder repositoryHolder;
    private final String scriptType;

    public OperatorScriptResultResolver(FlowSession session, String scriptType) {
        this(session.getRepositoryHolder(), scriptType);
    }

    public OperatorScriptResultResolver(IRepositoryHolder repositoryHolder, String scriptType) {
        this.repositoryHolder = repositoryHolder;
        this.scriptType = scriptType;
    }

    /** 唯一公有入口 */
    public List<IFlowOperator> resolve(Object scriptResult) { ... }

    private List<OperatorScriptElement> parse(Object scriptResult) { ... }
    private Map<String, IFlowOperator> load(List<OperatorKey> keys) { ... }
}
```

### 元素对象化（第二层的抽象结果）

```java
sealed interface OperatorScriptElement {
    record Direct(IFlowOperator operator) implements OperatorScriptElement { }
    record Pending(OperatorKey key) implements OperatorScriptElement { }
}
```

每个元素自己回答「我是什么、我是否有效」；主流程只剩 `parse → load → 按序还原`。这是第二层（差异下沉）自然导出的结构，不是单纯为了消除 `if`。

## 可验证性：先对，再好

架构质量的上限由业务正确性决定，而正确性只能由用例证明。落地为三条硬规矩：

1. **新增能力先写失败用例。** 没有红灯，就没有「问题存在」的证明，绿灯也就没有意义。
2. **重构的验收 = 行为契约零变化 + 既有断言语义零改动。** 只允许改调用形式（如 `resolve(...)` → `new Resolver(...).resolve(...)`），不允许顺手改断言。#308 的 12 个用例就按这条验收。
3. **端口（接口）只在「依赖在测试里无法真实构造」时引入**：时间、外部系统、随机数、网络、文件系统。
   - 正例：`FlowOperatorGateway`（外部用户体系）、`IRepositoryHolder`（数据库）
   - 反例：给一段纯计算逻辑加接口 + 实现，只为在测试里 mock 它

   **不要为了可测而抽象。** 每个端口都是一层间接，可读性要为它付费。

第 3 条是「抽象过度」在可验证性上的镜像：抽象解决「测不了」，不解决「测得慢」。

## 判定流程

写新类 / 改结构前按顺序过一遍，能答完再动手：

```
A0 分层
   这个模型属于业务 / 数据 / 技术细节哪一层？包位置对吗？
   是否在反向依赖（Domain 引技术、数据层写业务判断）？

A 职责
   A1 能用一句不含「和」的话说清它负责什么吗？
      └─ 不能 → 停；若答案是「一堆工具方法」，说明没有模型，不该建类
   A2 谁能调用它 / 它依赖谁 / 返回值归谁，三条边界都清楚吗？
   A3 公有方法排成一列，它们共享的是状态，还是只有包名？

B 抽象
   B1 这段行为的共性，工程里还有谁需要？是否需要唯一真源？
   B2 变的部分和不变的部分，是否被放进了同一个类？
   B3 新增一种情况时，是加文件还是改老方法的 if？（开闭验收）
   B4 对象与协作者是否在同一抽象层级？

C 实现与使用
   C1 调用方怎么用它？据此选定模式
   C2 命名是否体现了这个模式，且与实际职责一致？

D 形态
   D1 是否存在跨调用共享的上下文 → 必须构造注入
   D2 公有方法是否 > 1 且需调用方选择 → 收敛入口或拆类
   D3 依赖是否出现在方法签名里 → 改为字段
   D4 是否存在 static 可变字段 → 必须是 Context 单例

E 可验证
   E1 不起整套环境，能不能验证这一个行为？
   E2 重构有没有既有用例守护？断言是否零改动？
   E3 新增的端口是否必要（依赖是否真的无法真实构造）？
```

> 一句话判据：**如果调用方必须先读完整个类才能用对一个方法，这个类就写错了。**

## 允许的例外

以下形态不算违规，但**必须在类注释中写明属于哪一类**：

| 形态 | 允许理由 | 示例 |
|---|---|---|
| `XxxContext` / `XxxCache` / `XxxRegistry` 单例 | 全局唯一状态持有者，`getInstance()` 是唯一入口 | `RepositoryHolderContext`、`FlowRuntimeScriptLocalCache` |
| `XxxFactory` / `XxxBuilder` | 静态方法只负责创建对象，不承载业务行为 | `NodeFactory`、`ActionBuilder` |
| 值对象自身的语义 | 行为与类型强内聚，无外部依赖 | `OperatorKey.of/ofDefault`、`OperatorIdentity.of` |
| 枚举 / 常量类 | 无行为 | `OperatorIdentityMatchMode` |
| 框架要求的空构造 | 序列化 / `IMapConvertor` 反射需要 | `ActionDisplay`、实体类 |
| 单入口、无依赖的算法 | 只有 1 个公有方法，签名即语义 | `WorkflowStructureVerifier.compare` |

判断标准只有一条：**这个类的所有公有方法，是否都不需要外部上下文、且调用方不存在选择困难。** 有一条不满足，就不是例外。

注意：例外只豁免**形态**，不豁免**分层**与**命名**。一个静态方法放错层、起错名，照样是缺陷。

## 命名红线

| 后缀 | 要求 |
|---|---|
| `XxxResolver` / `Parser` / `Loader` / `Evaluator` | 必须是对象，构造注入依赖 |
| `XxxService` | 必须有实例状态或构造注入依赖；空私有构造 + `public static` 直接判为缺陷 |
| `XxxContext` / `Cache` / `Registry` | 只允许 `getInstance()` 一个静态入口 |
| `XxxFactory` / `Builder` | 内部不得执行回查、落库等业务流程 |
| `XxxUtil` / `Utils` / `Helper` / `Tool` | **禁止新增**；存量遇到时改成对象或归入正确的层，而不是继续加方法 |

## 评审清单

**分层**
- [ ] 模型的包位置与 DDD 层一致；Domain 里没有 JPA / SQL / HTTP / 上传格式 / 脚本引擎调用
- [ ] 数据层没有业务判断；技术层没有被 Domain 反向依赖

**职责**
- [ ] 一句话说清职责，且不含「和」
- [ ] 三条边界（谁能调 / 依赖谁 / 返回值归谁）明确
- [ ] 公有方法排成一列，共享的不只是包名

**抽象**
- [ ] 共性是唯一真源，不是复制粘贴的产物
- [ ] 会变的部分与不变的部分已经分开
- [ ] 新增一种情况是「加文件」而不是「改 if」（开闭验收）
- [ ] 没有为取一个字段而跨抽象层
- [ ] 没有为「一种差异」建一套继承或一个单实现接口

**实现与命名**
- [ ] 命名体现了所选模式，且与实际职责一致
- [ ] 一个类里没有出现两种以上模式的痕迹
- [ ] 新类注释里有一行用法示例

**形态**
- [ ] 依赖经构造注入，未出现在方法签名
- [ ] 公有入口唯一；多个近义重载已收敛
- [ ] 无 `private static` 可变字段
- [ ] 主流程方法未超过 40 行，无 3 个以上 `instanceof` 分支

**可验证**
- [ ] 不起整套环境即可验证该行为
- [ ] 新增能力有先行的失败用例；重构有既有用例守护且断言零改动
- [ ] 新增的端口是必要的（依赖确实无法真实构造）

## 自检命令

列出仓库中「空私有构造 + 公有静态方法」的候选类，逐个对照例外清单：

```bash
for f in $(grep -rl "private [A-Z][A-Za-z0-9_]*() {" --include="*.java" . | grep "src/main/java"); do
  n=$(grep -c "public static" "$f")
  [ "$n" -gt 0 ] && echo "$n  $f"
done | sort -rn
```

查分层渗透（Domain 模块里不该出现的依赖）：

```bash
grep -rn "jakarta.persistence\|org.springframework.web\|GroovyScript" \
  flow-engine-framework/src/main/java
```

包边界与抽象层无法靠命令判定，只能靠人：**这个包里的类，是不是因为同一个原因而修改？**

## 关联

- 样板改造：#308 `OperatorScriptResultResolver`
- 存量盘点（含三处分层渗透的处置）：#309
- 讨论来源：#310
