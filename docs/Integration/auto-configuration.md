# Spring Boot 自动配置

`flow-engine-starter` 通过 Spring Boot 自动配置把引擎单例与 Spring 容器打通。注册入口见 `flow-engine-starter/src/main/java/com/codingapi/flow/AutoConfiguration.java`。

## 1. 注册方式

双注册文件（Boot2 / Boot3 兼容）：

- `META-INF/spring.factories` → `EnableAutoConfiguration=com.codingapi.flow.AutoConfiguration`
- `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` → `com.codingapi.flow.AutoConfiguration`

`AutoConfiguration` 为 `@Configuration` + `@EnableConfigurationProperties(FlowProperties.class)`。
除 `SpringFlowEventPublisher`（带 `@ConditionalOnMissingBean` / `@ConditionalOnProperty`）外**无条件注解** ——
所需 Bean 缺失将导致启动失败。

## 2. 注册的 Bean 全清单

| @Bean | 依赖 | 作用 |
|---|---|---|
| `OperatorIdentityConfigurer` | `FlowProperties` | 启动时把 `codingapi.flow.identity.match-mode` 写入 framework 的 `OperatorIdentityContext` |
| `NodeViewJavaScriptCacheContextRegister` | **`NodeViewJavaScriptRepository`** | 构造器内执行 `NodeViewJavaScriptCacheContext.getInstance().setNodeViewJavaScriptRepository(repo)`（15 分钟缓存上下文） |
| `GatewayContextRegister` | **`FlowOperatorGateway`** | 把操作人网关灌入 `GatewayContext` 单例（`InitializingBean`） |
| `FlowScriptContextRegister` | `ApplicationContext` + **`FlowOperatorGateway`** + `FlowRecordRepository` | 给 `FlowScriptContext` 单例设置 `IBeanFactory`（转发 Spring 容器，脚本 `$bind` 依赖） |
| `RepositoryHolderContextRegister` | `WorkflowService` + `FlowRecordService` + 6 个仓储 + `GatewayContextRegister` | 把 8 个依赖灌入 `RepositoryHolderContext` 单例（`InitializingBean`） |
| `SpringFlowEventPublisher` | `ApplicationContext` | 事务提交后投递 + 按流程 id 分区串行（可用 `codingapi.flow.event.ordered=false` 关闭，关闭后回退事件框架直投；记录类事件取记录的 `processId`，子流程重置事件取主流程 id，`eventKey()` 为空时归入默认分区） |
| `FlowRecordService` | `FlowTodoRecordRepository` + `FlowTodoMergeRepository` + `FlowRecordRepository` | 记录服务 Bean |
| `WorkflowService` | `WorkflowVersionRepository` + `WorkflowRepository` + `WorkflowRuntimeRepository` | 流程设计服务 Bean |
| `FlowService` | `RepositoryHolderContextRegister`（仅保证顺序） | `new FlowService(RepositoryHolderContext.getInstance())`，业务入口 |
| `FlowDelayTaskRunner` | `RepositoryHolderContextRegister` | `ApplicationRunner + DisposableBean`：启动时 `DelayTaskManager.getInstance().start(...)` 加载延迟任务，销毁时 `close()` |
| `FlowExceptionHandlerResolver` | — | `HandlerExceptionResolver`（最高优先级）：沿 cause 链查找 `FlowException`，输出 `{ success:false, errCode, errMessage }`；非流程异常交回宿主解析器 |

## 3. Register 类（单例注入）

全部位于 `flow-engine-starter/src/main/java/com/codingapi/flow/register/`；除 `NodeViewJavaScriptCacheContextRegister`（构造器内注入）外均实现 `InitializingBean`：

```java
// OperatorIdentityConfigurer
@Override
public void afterPropertiesSet() {
    // framework 不依赖 Spring，模式通过静态持有者传递
    OperatorIdentityContext.getInstance().use(flowProperties.getIdentity().getMatchMode());
}

// GatewayContextRegister
@Override
public void afterPropertiesSet() {
    GatewayContext.getInstance().setFlowOperatorGateway(flowOperatorGateway);
}

// RepositoryHolderContextRegister
@Override
public void afterPropertiesSet() {
    RepositoryHolderContext.getInstance().register(
            workflowService, flowRecordService,
            parallelBranchRepository, delayTaskRepository,
            urgeIntervalRepository, flowOperatorAssignmentRepository,
            subProcessRepository, flowReissueRepository);
}

// FlowScriptContextRegister
@Override
public void afterPropertiesSet() {
    FlowScriptContext.getInstance().setBeanFactory(new IBeanFactory() {
        // getBean/getBeans 转发 Spring 容器
        // getRecordById 走 flowRecordRepository.get
        // getOperatorById/findOperatorsByIds 走 flowOperatorGateway
    });
}
```

## 4. api / query 模块装配

| 模块 | 装配 |
|---|---|
| `flow-engine-starter-api` | `@Configuration @ComponentScan("com.codingapi.flow.api")`。`WorkflowController` 注入 `FlowOperatorGateway` + `WorkflowRepository` 用于创建 Mock 实例；当前用户经 `UserContext.getInstance().current()` 强转 `IFlowOperator` |
| `flow-engine-starter-query` | `@Configuration @ComponentScan("com.codingapi.flow.query")` + `@Bean FlowRecordQueryService(FlowRecordEntityRepository, FlowTodoRecordEntityRepository)` → `FlowRecordQueryServiceImpl`（直接依赖 infra 的 JPA 仓储） |

## 5. 必选 / 可选实现清单

### 必须提供（缺失即启动失败）

| # | 接口/Bean | 说明 | 注入通道 |
|---|---|---|---|
| 1 | `FlowOperatorGateway` | 对接应用用户体系（`get(OperatorKey)` / `findByKeys(List<OperatorKey>)`） | `GatewayContextRegister` → `GatewayContext`；同时被 `FlowScriptContextRegister`、api Controller 依赖 |
| 2 | `IFlowOperator` 实现类 | 用户实体/DTO | 由 Gateway 返回，经 `FlowOperatorLocalThreadCache` 缓存 |
| 3 | `NodeViewJavaScriptRepository` | 节点视图 JS 持久化（infra 无实现） | `NodeViewJavaScriptCacheContextRegister` 构造器 |
| 4 | 13 个仓储接口实现 | 引入 `flow-engine-starter-infra-db` 则自动提供；否则自行实现 | `RepositoryHolderContextRegister` / `FlowRecordService` / `WorkflowService` |
| 5 | `FlowScriptExecutorGateway` + `FlowScriptRepositoryGateway` | 脚本执行/存储；由 `flow-engine-starter-infra-script` 自动装配（内部委托 springboot-script） | `FlowScriptGatewayContext` |

### 可选（有默认实现 / 按需替换）

| # | 扩展点 | 默认行为 | 替换方式 |
|---|---|---|---|
| 1 | `FlowIDGeneratorGateway` | 随机字母数字（18/10 位）；`generateRecordId()` 默认返回 0（依赖 DB 自增） | `FlowIDGeneratorGatewayContext.getInstance().setFlowIDGeneratorGateway(...)` |
| 2 | `WorkflowRepository.lockById` | default 空实现 | 持久化实现应使用数据库行锁（多实例部署） |
| 3 | `FlowScriptExecutorGateway` / `FlowScriptRepositoryGateway` | 引入 `flow-engine-starter-infra-script` 时自动提供生产实现 | 不引入时由集成方自行提供 |
| 4 | 当前登录用户 | — | `UserContext.getInstance().setCurrent(...)`（配合安全框架） |
| 5 | 默认脚本 | `DefaultScriptRegistry` | `ScriptRegistryContext.getInstance().setRegistry(...)` |
| 6 | 事件事务分发 | `SpringDefaultEventHandler`（发布即分发） | `codingapi.framework.event.transaction.enable=true` → 事务提交后分发 |

## 6. 配置项

| 配置前缀 | 作用 |
|---|---|
| `codingapi.flow.identity.match-mode` | 身份匹配模式：`USER_ONLY`（starter 默认，办理只比人员）/ `STRICT`（人员 + 身份，framework 默认）。启动时生效，不支持热切换 |
| `codingapi.script.tempValidTime` | 临时脚本有效期（默认 15 分钟） |
| `codingapi.script.shellMaxCacheSize` | 脚本编译缓存上限（默认 10240） |
| `codingapi.framework.handler-thread-pool-size` | 异步事件线程池大小（默认 20） |
| `codingapi.framework.event.transaction.enable` | 事件事务提交后分发开关（默认 false） |