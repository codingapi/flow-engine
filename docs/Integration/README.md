# Flow Engine 集成手册（后端）

> 面向业务项目的后端集成指南。本文档以仓库实际代码为依据，介绍 Flow Engine 工作流引擎允许下游（业务方）集成与扩展的全部能力，包括：**流程用户体系、流程默认脚本、流程事件机制、仓储抽象与持久化、Spring Boot 自动配置、REST API、Mock 模式、节点/动作/策略配置**等。

## 模块结构

| 模块 | 说明 | 集成角色 |
|------|------|----------|
| `flow-engine-framework` | 核心引擎：节点/动作/策略/脚本/服务/仓储接口（Spring 无关的领域核心） | 只读，一般不改动 |
| `flow-engine-starter` | Spring Boot 自动配置入口，把引擎单例与 Spring 容器打通 | 直接依赖 |
| `flow-engine-starter-interface` | 接口层父模块（聚合 `api` / `query`） | 由 starter 聚合 |
| `flow-engine-starter-interface/api` | 命令 REST API（发起/审批/撤销/催办/删除 + 流程设计 CRUD） | 可选依赖 |
| `flow-engine-starter-interface/query` | 查询 REST API（待办/已办/抄送/全部列表） | 可选依赖 |
| `flow-engine-starter-infra` | 基础设施父模块（聚合 `db` / `script`） | 由 starter 聚合 |
| `flow-engine-starter-infra/db` | JPA 持久化实现（12 张 `t_flow_*` 表 + 12 个仓储实现） | 可直接依赖；也可自行实现仓储接口替换 |
| `flow-engine-starter-infra/script` | 脚本执行/存储 Gateway 实现（`t_script_key`） | `flow-engine-starter` 已聚合；也可单独引入 |
| `flow-engine-example` | 下游集成范本（用户体系、事件订阅、脚本仓储、安全） | 参考实现 |

## 下游需要具备的能力（概览）

使用 `flow-engine-starter` 时，集成方需要提供以下 Spring Bean / 基础表，否则自动配置无法完成：

| # | 必须提供 | 说明 | 对应文档 |
|---|----------|------|----------|
| 1 | `FlowOperatorGateway` | 对接应用用户体系的防腐层（`get(OperatorKey)` / `findByKeys(List<OperatorKey>)`） | [流程用户体系](./user-integration.md) |
| 2 | `IFlowOperator` 实现类 | 用户实体/DTO，实现 `getUserId/getName/isFlowManager/forwardOperator` | [流程用户体系](./user-integration.md) |
| 3 | `NodeViewJavaScriptRepository` | 节点视图 JS 持久化（infra 不提供，需自建） | [仓储抽象](./repository-integration.md) |
| 4 | 脚本表 `t_script_key` | 由 `springboot-script-starter` 自动装配持久化实现；业务方提供数据库表，flow 侧只负责 key/ref 边界 | [流程默认脚本](./script-integration.md) |
| 5 | 13 个仓储接口（仅当不引入 `flow-engine-starter-infra-db` 时） | 自行实现存储 | [仓储抽象](./repository-integration.md) |

## 文档目录

| 文档 | 内容 |
|------|------|
| [快速开始](./quick-start.md) | 最小集成步骤：引入依赖 → 提供 Bean → 编写流程 → 发起流程 |
| [流程用户体系](./user-integration.md) | `FlowOperatorGateway` / `IFlowOperator` / `GatewayContext` / 线程缓存 / 当前登录人 |
| [多身份参与](./operator-identity.md) | 同一人员多身份：身份 SPI、请求声明、查询范围、判定模式（`USER_ONLY`/`STRICT`）、数据结构 |
| [流程默认脚本](./script-integration.md) | 12 种脚本类型、REF 模型与 JSON 边界、`GroovyScriptRequest` API、`$bind`、默认脚本替换、运行时快照、脚本表结构 |
| [流程事件机制](./event-integration.md) | 12 种事件、`FlowEventPublisher`、`IHandler` 订阅、异步分发管道、事务变体、推送时机 |
| [仓储抽象与持久化](./repository-integration.md) | `IRepositoryHolder`、13 个仓储接口（含 12 个 JPA 实现 + 需自行实现的 `NodeViewJavaScriptRepository`）、脚本仓储、锁机制 |
| [Spring Boot 自动配置](./auto-configuration.md) | `AutoConfiguration` 10 个 Bean、5 个启动注册器、必选/可选 Bean 清单、配置项 |
| [REST API](./rest-api.md) | 5 个 Controller、`mockKey`/`operatorId` 分流机制、请求/响应结构 |
| [Mock 模式](./mock-mode.md) | 全内存沙箱 `MockInstance`、15 分钟过期、接入方式 |
| [节点/动作/策略扩展](./extension-points.md) | 19 种节点 × 9 种动作 × 15 种节点策略 × 2 种流程策略，扩展方式 |
| [编程式 API](./programmatic-api.md) | `WorkflowBuilder`/`FlowFormBuilder` 构建流程、`FlowService` 服务编排、查询服务 |

## 核心架构速览

### 单例上下文家族（框架层，无 Spring 注解）

引擎核心以「静态单例 + Setter 注入」模式运作，Spring 集成由 starter 的 `*Register`（`InitializingBean`）在启动时把 Bean 「灌入」单例：

| 单例 | 作用 | 注入来源 |
|------|------|----------|
| `GatewayContext` | 操作人网关持有者（带线程缓存） | `GatewayContextRegister` |
| `RepositoryHolderContext` | 资源持有者（8 个仓储/服务） | `RepositoryHolderContextRegister` |
| `FlowScriptContext` | 脚本 `$bind` 上下文（`IBeanFactory`） | `FlowScriptContextRegister` |
| `FlowIDGeneratorGatewayContext` | ID 生成器（可替换扩展点） | 默认内建，可选替换 |
| `NodeViewJavaScriptCacheContext` | 节点视图 JS 缓存（15 分钟） | `NodeViewJavaScriptCacheContextRegister` |
| `FlowOperatorLocalThreadCache` | 操作人线程缓存（键含身份） | 引擎内部使用 |
| `FlowRuntimeScriptLocalCache` | 脚本快照线程缓存 | 引擎内部使用 |
| `OperatorIdentityContext` | 身份匹配模式（可变全局配置，默认 `STRICT`） | `OperatorIdentityConfigurer`（starter 启动时写入） |
| `MockInstanceFactory` | Mock 沙箱工厂 | api 模块调用 |

### 执行链路

```
REST 请求 → FlowRecordController
  （mockKey 分流 Mock / 生产；operatorId 覆盖当前用户；X-Operator-Identity 声明身份）
  → FlowService（@Transactional，清线程缓存）
    → FlowXxxService（create / action / revoke / delete / urge / detail /
                      processNodes / resetSubProcess / reissue / forceSync）
      → FlowSession（不可变会话）→ 节点 handle → 动作 run → 策略执行
      → repositoryHolder.saveRecords（落库）
      → FlowEventPublisher.push（推送事件；starter 下事务提交后按流程分区串行）
```

## 版本约定

- 引擎版本：`0.4.0-SNAPSHOT`（根 pom `revision`）
- 外部框架依赖（根 pom `codingapi.framework.version = 17.3.4`）：
  - `com.codingapi.springboot:springboot-starter` —— 事件体系（`EventPusher`/`IHandler`）、`UserContext`、`LocaleMessageException`
  - `com.codingapi.script:springboot-script-starter` —— Groovy 脚本引擎（`ScriptKeyRef`/REF 注解/`t_script_key` 仓储/REST）
  - `com.codingapi.springboot:springboot-starter-data-fast` —— `FastRepository`（JPA 仓储基类）
- Java 17、Spring Boot 3.5.9