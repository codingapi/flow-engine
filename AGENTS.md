# AGENTS.md

本文件为 Codex (Codex.ai/code) 在本项目中工作时提供指导。

## 项目概述

Flow Engine 是一个企业级工作流引擎，基于 Java 17 和 Spring Boot 3.5.9 构建（当前版本 0.3.0-SNAPSHOT）。

### 核心模块

| 模块 | 说明 |
|------|------|
| `flow-engine-framework` | 核心工作流引擎框架（节点/动作/策略/脚本/服务） |
| `flow-engine-starter` | Spring Boot 自动配置入口 |
| `flow-engine-starter-api` | REST API 层 |
| `flow-engine-starter-infra` | 实现集合（pom 聚合，下含 `infra-db` / `infra-groovy`） |
| `flow-engine-starter-query` | 查询层 |
| `flow-engine-example` | 示例应用 |

### 框架层包结构

| 包路径 | 职责 |
|--------|------|
| `com.codingapi.flow.node` | 19 种流程节点类型 |
| `com.codingapi.flow.action` | 9 种动作类型 |
| `com.codingapi.flow.strategy` | 节点策略和工作流策略 |
| `com.codingapi.flow.script` | 脚本引用与执行编排（不依赖脚本引擎） |
| `com.codingapi.flow.repository` | 仓储接口定义 |
| `com.codingapi.flow.builder` | 建造者模式实现 |
| `com.codingapi.flow.manager` | 业务管理器 |
| `com.codingapi.flow.service` | 业务服务层 |

## 核心架构

理解以下跨文件的模式后再动手改动，可避免破坏引擎一致性。

### 服务编排模式（FlowService）

`FlowService`（`flow-engine-framework/.../service/FlowService.java`）是 `@Transactional` 业务入口，共 10 个入口方法（detail / processNodes / create / action / revoke / delete / urge / resetSubProcess / reissue / forceSync）。**每个流程操作对应一个独立的 `FlowXxxService`**（`FlowCreateService` / `FlowActionService` / `FlowRevokeService` / `FlowDeleteService` / `FlowUrgeService` / `FlowDetailService` / `FlowProcessNodeService` / `FlowSubProcessResetService` / `FlowSubProcessResultService` / `FlowDelayTriggerService` / `OperatorAssignmentService` 等），通过 `IRepositoryHolder` 注入依赖，且每次操作前调用 `FlowOperatorLocalThreadCache.getInstance().clear()` 与 `FlowRuntimeScriptLocalCache` 清理线程缓存。新增流程操作应沿用此模式：新建 `FlowXxxService(request, repositoryHolder)`，并在 `FlowService` 暴露一个入口方法。

### 仓储持有者（IRepositoryHolder）

服务层不直接注入仓储，而是通过 `IRepositoryHolder` 获取 `FlowRecordService` / `WorkflowService` / `FlowOperatorGateway` 等依赖。两个实现：
- `RepositoryHolderContext` — 生产，单例，由 `flow-engine-starter` 自动配置注册
- `MockRepositoryHolder` — 测试 / Mock 场景

REST 层通过请求参数 `mockKey` 分流到 Mock 实例（见 `FlowRecordController.loadFlowService()` / `loadCurrentOperatorId()`）；`operatorId` 也可由该参数覆盖，便于无登录态测试。

### 流程记录生命周期

三类记录紧密绑定，须保持一致：
- `FlowRecord` — 流程执行记录（TODO / DONE 状态，`isTodo()` / `isDone()` / `isFinish()`）
- `FlowTodoRecord` — 待办记录
- `FlowTodoMerge` — 待办合并关系（开启记录合并 `isMergeable()` 时产生）

保存走 `FlowRecordSaveService.saveAll()`，单次调用顺序执行 `saveRecords → saveTodoMargeRecords → removeTodoMergeRecords`，保证三者一致。删除整条流程走 `FlowRecordService.deleteFlowRecord()`，按 合并关系 → 待办 → 流程记录 顺序清理。

### 节点 / 动作 / 策略三元组

19 种节点（`node/nodes/`）× 9 种动作（`action/actions/`），行为由策略（`strategy/node/`、`strategy/workflow/`）驱动而非继承扩展：
- `NodeStrategyManager` 持有节点策略（如 `RevokeStrategy`、`OperatorLoadStrategy`、`RecordMergeStrategy`）
- `ActionManager` 持有节点动作
- 节点类型常量见 `StartNode.NODE_TYPE`（= `NodeType.START.name()`），`FlowRecord.isNodeType(String)` 用于按类型判定


### 脚本 Gateway（issue #316）

`flow-engine-framework` 主源码零脚本引擎依赖。流程定义的 `script` 字段是不透明引用，由 `com.codingapi.flow.gateway` 的 `IScriptExecutor` / `IScriptResolver` / `IScriptEditor` 三个端口解释，装配入口是 `FlowScriptGatewayContext`（显式注册优先，否则 JDK `ServiceLoader` 发现 `IScriptGatewayProvider`）。自有 `@FlowScriptRef` 注解与 `ScriptRefScanner` 负责扫描并回写引用，替代外部脚本库的注解扫描器。

`infra-groovy` 默认 key 模式、可选 `flow.script.ref-mode=inline` 正文模式；前端 `flow-design` 通过上下文注入对应 Provider。接入方提供自定义 `IScriptGatewayProvider` Bean 时优先（` @ConditionalOnMissingBean`）。修改脚本相关代码前须确认「framework 主源码不得出现 `com.codingapi.springboot.script` import」，由 `FrameworkScriptDependencyTest` 守护。

### 事件（IFlowEvent + FlowEventPublisher）

12 种事件：开始 / 待办 / 已办 / 完成 / 催办 / 撤销（`FlowRecordRevokeEvent`）/ 删除（`FlowRecordDeleteEvent`）/ 子流程重置（`FlowSubProcessResetEvent`）/ 减签（`FlowRecordReduceAuditEvent`）/ 二次发起（`FlowRecordReissueEvent`）/ 保存（`FlowRecordSaveEvent`，由 `FlowRecordSaveService.saveAll()` 按实际落库记录逐条推送）/ 强制同步（`FlowRecordForceSyncEvent`，每个被同步实例一条）。操作完成后用 `FlowEventPublisher.push(event)` 推送（**禁止**直接调用 `EventPusher`）；引入 starter 时由 `SpringFlowEventPublisher` 保证「事务提交后投递 + 按 `eventKey()`（默认 processId）分区串行」，未注册实现时自动回退 `EventPusher`。记录类事件携带 `FlowRecord` + `mock` 标记，重置事件携带新旧聚合组快照。外部可用 Spring `@EventListener` 订阅。

### API 模块划分

- **命令操作**：`flow-engine-starter-api` — `FlowRecordController`（`/api/cmd/record`：create / action / revoke / delete / urge / detail / processNodes / subProcess/reset / reissue）、`WorkflowController`（`/api/cmd/workflow`：流程设计 CRUD 及导入导出）与 `NodeViewJavaScriptController`（`/api/cmd/node-view`：节点视图脚本 getScript / save）
- **查询**：`flow-engine-starter-query` — `FlowRecordQueryController`（`/api/query/record`：list / todo / done / notify）与 `WorkflowQueryController`（`/api/query/workflow`：list / options / versions）
- **持久化**：`flow-engine-starter-infra-db` — JPA 实体与仓储实现（达梦方言配置见 example）
- **脚本能力**：`flow-engine-starter-infra-groovy` — 三个脚本 Gateway 端口的 key / inline 实现与三类脚本持久化

## 常用命令

### 构建与测试

```bash
# 构建整个项目
./mvnw clean install

# 运行所有测试
./mvnw test

# 运行特定模块的测试
./mvnw test -pl flow-engine-framework

# 运行特定的测试类
./mvnw test -Dtest=ScriptRuntimeContextTest

# 运行示例应用
cd flow-engine-example && mvn spring-boot:run
```

## 开发规范

### GitHub Issue 标准处理流程

处理任何来自 GitHub 的 issue 时，必须遵循 [docs/conventions/workflow/github-issue.md](./docs/conventions/workflow/github-issue.md)：

1. **定位阶段**可只读代码分析，不必创建 worktree；
2. **定位完成后先回复 issue**，说明根因与处理方案；
3. **实际改代码必须使用 git worktree + 特性分支**（worktree 仅以 `dev` 代码为基线），不得在主工作区直接修改；
4. 修复需测试先行并完成本地编译/测试验证；
5. 完成后**只推送该 issue 的特性分支到 GitHub**：提交内容、推送与 issue 关联均以该特性分支为准，**不合并 `dev`**；是否合并 `dev` 由人工决定，任务完成时仅提示分支与 PR 链接；
6. 提交信息使用 `Closes #<issue编号>` 关联 issue；进入默认分支后自动关闭，未自动关闭时需用户确认后手动关闭；
7. **特性分支推送到 GitHub 后再回复 issue**，说明修复内容、验证结果与推送分支/提交；未推送前不得发布完成回复（定位回复不受此限）；**回复涉及代码改动时必须附「仓库 + 分支 + 提交号(SHA) + PR 链接」，无代码改动需注明**。

### 基本规范

- **与用户沟通及编写文档时，所有内容必须使用中文表述**
- **修改任何文档前必须先读 [文档编写与维护规范](./docs/conventions/docs/documentation.md)**：四类文档各有唯一归属，过程记录不入 `conventions/`，代码是唯一事实源
- **在每次修改代码以后，要执行本地化的编译验证确保代码没有错误**
- Java 代码遵循 Spring Boot 规范

### 模型设计（分层 → 职责 → 抽象 → 实现）

写新类 / 改结构前必须遵守 [docs/conventions/design/model-design.md](./docs/conventions/design/model-design.md)，顺序不可颠倒：

0. **分层**：先判它属于业务（Domain）/ 数据（Repository）/ 技术细节（Infrastructure）哪一层，包位置对不对；Domain 不得依赖 JPA、HTTP、脚本引擎、上传格式处理；数据层不写业务判断。
1. **职责**：一句话说清它为什么存在（不含「和」）；三条边界（谁能调用 / 依赖谁 / 返回值归谁）明确；名字能反推职责。
2. **抽象**：共性提炼为唯一真源（不是复用，是唯一真源）；会变的部分与不变的部分分开；不跨抽象层取字段。
3. **实现与命名**：按调用方的使用方式选模式（对象 / 策略 / 工厂 / Context / 事件 / 网关 / 仓储），命名必须体现模式；模式反推拆分。
4. **形态**：禁止「空私有构造 + 公有静态方法」的工具类；上下文一律**构造注入**；**一个对象一个公有入口**；静态方法只允许无状态纯计算与类型自身语义；`private static` 可变字段必须收敛到 `XxxContext` / `XxxCache`。

同一规则在包 / 类 / 方法三个尺度上递归适用，评审时追问：**这一层的职责和上一层是不是同一个粒度？**

验收两条：**易维护**（新增一种能力 = 加文件，不改老流程的 `if`）+ **可验证**（新增先有失败用例；重构只能改调用形式，断言零改动）。

### 多身份（Operator Identity）

改 `com.codingapi.flow.operator` 或任何涉及「人员 + 身份」的代码前，必须先读 [多身份参与模型](./docs/capabilities/flow-engine-framework/operator-identity.md)。四条硬线：

- **不得新增** `(long operatorId, String identity)` 形式的公开签名，一律传 `OperatorKey`；
- 「是否同一参与人」只允许调 `OperatorKey#matches(..., mode)`，禁止内联 id/identity 比较；
- 参与人键（缓存键 / Map 键 / 去重键）只允许由 `OperatorKey#key()` 产生，禁止自行拼字符串；
- 匹配模式只能改变**判定**，不得在方法体里读 `matchMode()` 去改变**数据格式**（待办合并键、响应去重键）。

接入方式与落库口径见 [集成说明](./docs/Integration/operator-identity.md)。

### 测试规范

本项目后端采用 JUnit 5 进行单元测试。

**测试文件位置：**

- 测试文件放在 `src/test/java/` 目录下，与源代码同级的测试目录中
- 测试文件命名：`*Test.java`

**测试编写流程：**

1. **Red（红灯）**：先编写测试用例，明确预期行为
2. **Green（绿灯）**：编写最小代码使测试通过
3. **Refactor（重构）**：优化代码结构，运行全部测试确认不回归

**测试用例设计要求：**

- 每个测试用例需明确：测试目标、前置条件、执行步骤、期望断言
- 优先测试核心业务逻辑（Service、Manager、Converter、Utils 等）
- 测试应该有确定性结果，避免依赖外部状态

**测试命令：**

```bash
# 运行所有测试
./mvnw test

# 运行特定模块的测试
./mvnw test -pl flow-engine-framework

# 运行特定的测试类
./mvnw test -Dtest=ScriptRuntimeContextTest

# 运行特定包的测试（使用 Maven surefire）
./mvnw test -pl flow-engine-framework -Dtest=**/script/**
```

**示例（基于 flow-engine-framework 的脚本测试）：**

```java
package com.codingapi.flow.script;

import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.springboot.script.GroovyScript;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScriptRuntimeContextTest {

    @Test
    void should_execute_groovy_script() {
        // given
        String script = "def run(abc){return 1}";
        String key = FlowIDGeneratorGatewayContext.getInstance().generateFlowScriptKey();
        GroovyScript groovyScript = GroovyScript
                .builder(key)
                .script(script)
                .method("run")
                .returnType(Integer.class)
                .requests(Map.of("abc", Integer.class))
                .build();

        // when
        int value = groovyScript.invoke(1);

        // then
        assertEquals(1, value);
    }
}
```

<!-- PKR-START -->
## PKR 知识查阅（编码前必须）

进入计划模式或实现功能前，**必须按以下优先级查阅**：

### ⚠️ 开发规范（最高优先级，必须严格遵守）

1. [docs/conventions/index.md](./docs/conventions/index.md) — 项目开发规范

**规范具有最高优先级。** 所有代码必须遵循已注册的 Convention，违反规范的代码视为缺陷。
编码前必须逐条检查相关规范，确保命名、结构、模式完全符合要求。

### 已有能力（必须复用，禁止重复实现）

2. [docs/capabilities/index.md](./docs/capabilities/index.md) — 已有可复用能力

已有能力必须复用，禁止重新实现。优先组合已有能力解决问题。

### 计划模式约束

计划方案中必须包含：
1. **遵循了哪些规范** — 列出遵守的 Convention（必须首先说明）
2. **复用了哪些已有能力** — 列出从 PKR 中找到并复用的 Capability
3. **是否有新增能力** — 如果本次开发产生了可复用的新能力，完成后通过 `/pkr-add` 注册

### 知识管理命令

| 命令 | 用途 |
|------|------|
| `/pkr-init` | 扫描项目，发现候选能力和规范（自动跳过已有文档） |
| `/pkr-sync` | 全量同步，对比代码变更 |
| `/pkr-update <module>/<name> [desc]` | 单项更新，可带描述指导更新 |
| `/pkr-add <module>/<name> <desc>` | 从代码/框架扫描注册 |
| `/pkr-add plan <module>/<name> <desc>` | 注册计划中的能力 |
| `/pkr-export <module> ...` | 导出模块文档供其他项目使用 |
<!-- PKR-END -->
