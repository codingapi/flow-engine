# 能力（Capabilities）

> 🔄 此文件由 `rebuild_pkr_index.py` 自动生成，请勿手动编辑。

## ✅ 已实现

| 名称 | 模块 | 描述 | 范围 | 来源 |
|------|------|------|------|------|
| [commons/lang3](./commons/lang3.md) | commons | Apache Commons 工具库，提供字符串、集合、IO 等通用工具方法 | 后端 | 框架:Apache Commons |
| [flow-engine-framework/action](./flow-engine-framework/action.md) | flow-engine-framework | 流程动作体系，包含 9 种动作类型、动作接口和动作工厂 | 后端 | 项目自有 |
| [flow-engine-framework/delay](./flow-engine-framework/delay.md) | flow-engine-framework | 延迟任务调度能力，支持延迟节点的定时触发、任务持久化与共享调度线程 | 后端 | 项目自有 |
| [flow-engine-framework/exception](./flow-engine-framework/exception.md) | flow-engine-framework | 流程异常体系，包含异常基类和 6 种业务异常子类 | 后端 | 项目自有 |
| [flow-engine-framework/flow-service](./flow-engine-framework/flow-service.md) | flow-engine-framework | 流程服务层，封装流程的创建、审批、撤销、催办等核心业务操作 | 后端 | 项目自有 |
| [flow-engine-framework/gateway-context](./flow-engine-framework/gateway-context.md) | flow-engine-framework | 网关上下文，提供操作者网关的注入和线程级缓存 | 后端 | 项目自有 |
| [flow-engine-framework/node-manager](./flow-engine-framework/node-manager.md) | flow-engine-framework | 流程节点管理器，负责节点查找、下一节点计算和节点状态管理 | 后端 | 项目自有 |
| [flow-engine-framework/node-strategy](./flow-engine-framework/node-strategy.md) | flow-engine-framework | 节点策略体系，包含 15 种策略类型、策略接口、策略工厂和策略管理器 | 后端 | 项目自有 |
| [flow-engine-framework/node](./flow-engine-framework/node.md) | flow-engine-framework | 流程节点体系，包含 19 种节点类型、节点接口层次和节点工厂 | 后端 | 项目自有 |
| [flow-engine-framework/node-view-javascript](./flow-engine-framework/node-view-javascript.md) | flow-engine-framework | 节点视图脚本能力，支持视图脚本的缓存、保存与查询（含缓存自动清理） | 后端 | 项目自有 |
| [flow-engine-framework/operator-assignment](./flow-engine-framework/operator-assignment.md) | flow-engine-framework | 操作人分配能力，支持发起人/审批人设定的分配校验与落库（含身份） | 后端 | 项目自有 |
| [flow-engine-framework/operator-identity](./flow-engine-framework/operator-identity.md) | flow-engine-framework | 多身份参与模型，身份值对象、参与人标识、匹配模式策略与两个唯一真源（相等判定、键生成） | 后端 | 项目自有 |
| [flow-engine-framework/repository](./flow-engine-framework/repository.md) | flow-engine-framework | 仓储抽象层，定义流程引擎的持久化接口和仓储持有者上下文 | 后端 | 项目自有 |
| [flow-engine-framework/script](./flow-engine-framework/script.md) | flow-engine-framework | Groovy 脚本 REF 模型：业务对象持 FlowScriptRef，持久化只写 key，执行/存储经 Gateway 下沉到 infra-script | 后端 | 项目自有 |
| [flow-engine-framework/sub-process](./flow-engine-framework/sub-process.md) | flow-engine-framework | 子流程聚合执行能力，支持批量创建、主流程等待、脚本结果判定、异常跳转与数据重置（退回重走） | 后端 | 项目自有 |
| [flow-engine-framework/workflow-strategy](./flow-engine-framework/workflow-strategy.md) | flow-engine-framework | 工作流级别策略体系，包含策略接口、工厂和具体策略实现 | 后端 | 项目自有 |
| [flow-engine-framework/workflow](./flow-engine-framework/workflow.md) | flow-engine-framework | 工作流引擎核心模型，包含流程定义、构建器、版本管理和运行时快照 | 后端 | 项目自有 |
| [flow-engine-starter/auto-configuration](./flow-engine-starter/auto-configuration.md) | flow-engine-starter | Spring Boot 自动配置入口，注册流程引擎的核心组件和仓储上下文 | 后端 | 项目自有 |
| [lombok/lombok](./lombok/lombok.md) | lombok | Lombok 代码简化工具，通过注解自动生成 getter/setter/builder 等样板代码 | 后端 | 框架:Lombok |
| [springboot/cache](./springboot/cache.md) | springboot | 手写 LRU 本地缓存能力（LinkedHashCache/WorkflowRuntimeCache），通过 LinkedHashMap accessOrder 实现 | 后端 | 框架:Spring Boot |
| [springboot/data-jpa](./springboot/data-jpa.md) | springboot | Spring Data JPA 能力，提供 ORM、Repository 抽象和分页查询 | 后端 | 框架:Spring Boot |
| [springboot/ioc](./springboot/ioc.md) | springboot | Spring Framework IoC 容器、依赖注入、AOP 和事件发布 | 后端 | 框架:Spring Boot |
| [springboot/web](./springboot/web.md) | springboot | Spring Boot Web 能力，提供 REST API、Controller 和请求处理 | 后端 | 框架:Spring Boot |

---

**统计**: 共 23 篇 — 已实现 23 / 计划中 0 / 已废弃 0
