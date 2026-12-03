# 流程事件机制

引擎通过事件通知下游业务系统「发生了什么」。所有流程事件为**异步事件**，业务方通过实现 `IHandler<T>` 接口订阅。引擎不提供任何内置消息发送（站内信/IM/邮件），消息推送由订阅方自行实现。

## 1. 事件体系

### 1.1 接口层级

```java
package com.codingapi.flow.event;

import com.codingapi.springboot.framework.event.IAsyncEvent;

/** 流程触发的异步事件 */
public interface IFlowEvent extends IAsyncEvent {
    boolean isMock();
}
```

`IAsyncEvent` 来自外部框架 `springboot-starter`：

```java
public interface IEvent extends Serializable {}       // 默认同步事件标记
public interface ISyncEvent extends IEvent {}         // 同步事件标记
public interface IAsyncEvent extends IEvent {}        // 异步事件标记 ← IFlowEvent 继承它
```

同步/异步由 `DomainEventContext.push` 的 `instanceof` 判定：`IAsyncEvent` → 异步（线程池执行）；`ISyncEvent`/裸 `IEvent` → 同步（发布线程内联执行）。

### 1.2 十二种事件

记录类事件均携带 `FlowRecord`（或当前记录）与 `boolean mock` 标记（Mock 模式为 `true`）。

| 事件类 | 触发时机 | 构造参数 | 访问器 |
|---|---|---|---|
| `FlowRecordStartEvent` | 流程发起（每条新建记录） | `FlowRecord, boolean mock` | `getFlowRecord()` / `isMock()` |
| `FlowRecordTodoEvent` | 生成待办记录 | `FlowRecord, boolean mock` | `getFlowRecord()` / `isMock()` |
| `FlowRecordDoneEvent` | 记录办结 | `FlowRecord, boolean mock` | `getFlowRecord()` / `isMock()` |
| `FlowRecordFinishEvent` | 流程**正常完成**（结束节点） | `FlowRecord, boolean mock` | `getFlowRecord()` / `isMock()` |
| `FlowRecordRevokeEvent` | 撤销（被撤销的后置记录） | `FlowRecord currentRecord, boolean mock` | `getCurrentRecord()` / `isMock()` |
| `FlowRecordUrgeEvent` | 催办（每条待办） | `FlowRecord, IFlowOperator urgeOperator, boolean mock` | `getFlowRecord()` / `getUrgeOperator()` / `isMock()` |
| `FlowRecordDeleteEvent` | 删除未流转实例（开始节点） | `FlowRecord, boolean mock` | `getFlowRecord()` / `isMock()` |
| `FlowRecordReduceAuditEvent` | 减签（每条被撤下的记录） | `FlowRecord, long reduceOperatorId, boolean mock` | `getFlowRecord()` / `getReduceOperatorId()` / `isMock()` |
| `FlowSubProcessResetEvent` | 子流程数据重置（issue #219） | `SubProcessRecord oldRecord, SubProcessRecord newRecord, long resetRecordId, IFlowOperator resetOperator, boolean mock` | `getOldRecord()` / `getNewRecord()` / `getResetRecordId()` / `getResetOperator()` / `isMock()` |
| `FlowRecordReissueEvent` | 已完成流程二次发起（issue #272） | `FlowRecord sourceRecord, FlowRecord newRecord, IFlowOperator operator, boolean mock` | `getSourceRecord()` / `getNewRecord()` / `getOperator()` / `isMock()` |
| `FlowRecordSaveEvent` | 流程记录保存（每条实际落库记录，issue #280） | `FlowRecord, boolean mock` | `getFlowRecord()` / `isMock()` |
| `FlowRecordForceSyncEvent` | 运行中实例强制同步最新流程设计（issue #281） | `FlowRecord flowRecord, long oldWorkRuntimeId, long newWorkRuntimeId, boolean mock` | `getFlowRecord()` / `getOldWorkRuntimeId()` / `getNewWorkRuntimeId()` / `isMock()` |

**子流程重置事件订阅须知**：

| 关注点 | 约定 |
|---|---|
| 新旧聚合组 | `oldRecord` 为被取代的旧聚合组快照（含全部旧实例流程id）；`newRecord` 为新聚合组，继承实例沿用原流程id、重建实例为新流程id，重建实例的 `getSourceProcessId()` 指向被替换的旧实例 |
| 收敛方式 | 引入 starter 时同一主流程的事件按产生顺序串行到达（同时伴随 `RevokeEvent`/`StartEvent`/`TodoEvent`）；仍建议按「同一 `parentRecordId` + 节点维度下最大聚合组 id 为活跃组」幂等覆盖，禁止增量累加 |
| 丢事件对账 | `oldRecord` id 与订阅方当前活跃组不一致时，视为丢事件，调用 `/api/cmd/record/processNodes` 全量对账 |
| 旧数据 | 旧实例记录不删除（仅标记聚合组已取代），订阅方需自行将旧流程id数据标记失效 |

范例（`FlowRecordUrgeEvent.java`，唯一带三个字段的事件）：

```java
@Getter
@AllArgsConstructor
public class FlowRecordUrgeEvent implements IFlowEvent {
    private final FlowRecord flowRecord;
    private final IFlowOperator urgeOperator;
    private final boolean mock;
}
```

### 1.3 事件携带的 `FlowRecord` 关键内容

`FlowRecord`（`flow-engine-framework/.../record/FlowRecord.java`）提供：

- 基本信息：`getId()`、`getProcessId()`、`getWorkTitle()`、`getWorkCode()`、`getNodeId()`、`getNodeType()`、`getNodeName()`、`getTitle()`、`getFormData()`（`Map<String,Object>`）
- 操作人：`getCurrentOperatorId/Name/Identity()`、`getSubmitOperatorId/Name/Identity()`、`getCreateOperatorId/Name/Identity()`、`getForwardOperatorId/Name/Identity()`、`getHandleOperatorId/Name/Identity()`（办理人，issue #306）
- 状态：`isTodo()`、`isDone()`、`isFinish()`、`isAutoDone()`、`isShow()`、`isNotEndNode()`、`isPendingApproval()`（待审批，含顺序审批未激活的隐藏记录）
- 抄送标记：`isNotify()`
- 动作：`getActionId()`、`getActionType()`、`getActionName()`、`getAdvice()`
- 并行：`getParallelId()`、`getParallelBranchNodeId()`、`getParallelBranchTotal()`
- 时间：`getCreateTime()`、`getUpdateTime()`、`getFinishTime()`、`getTimeoutTime()`

## 2. 推送：`FlowEventPublisher`（引擎内统一入口）

引擎内部**不再直接调用** `EventPusher`，统一走 `com.codingapi.flow.event.FlowEventPublisher`：

```java
FlowEventPublisher.push(new FlowRecordStartEvent(flowRecord, session.isMock()));
```

`FlowEventPublisher` 是门面，行为取决于是否注册了发布器实现（`IFlowEventPublisher`）：

| 场景 | 行为 |
|---|---|
| 引入 `flow-engine-starter`（默认） | 由 `SpringFlowEventPublisher` 投递：**事务提交后**才投递、按 `IFlowEvent.eventKey()`（默认流程id）分区**串行**，见 4.5 |
| 仅使用 framework / 单元测试 | **回退**为 `EventPusher.push`，与旧版本行为一致 |
| 配置 `codingapi.flow.event.ordered=false` | 不注册实现，回退为 `EventPusher.push` |

底层 `EventPusher`（回退路径）语义：

```java
package com.codingapi.springboot.framework.event;

/** 事件推送助手 */
public class EventPusher {

    /** 推送事件。默认自动检测循环事件，出现循环事件时抛出循环调用异常。 */
    public static void push(IEvent event) {
        push(event, false);
    }

    /** hasLoopEvent=true 时跳过循环事件检测 */
    public static void push(IEvent event, boolean hasLoopEvent) {
        DomainEventContext.getInstance().push(event, hasLoopEvent);
    }
}
```

### 引擎内推送事件的位置

| 位置 | 推送内容 |
|---|---|
| `FlowCreateService.create()` | 每条新建记录：`StartEvent` + `TodoEvent` |
| `PassAction.run()` | 当前记录 `DoneEvent`；顺序多人激活 `TodoEvent`；或签/并签自动办结他人 `DoneEvent`；抄送记录 `DoneEvent`；委托回退 `TodoEvent`；下游节点记录 `TodoEvent`（抄送为 `DoneEvent`） |
| `RejectAction.run()` | 当前记录 `DoneEvent` + 回退新记录 `TodoEvent` |
| `ReturnAction.run()` | 当前记录 `DoneEvent` + 退回节点新记录 `TodoEvent` |
| `AddAuditAction.run()` | 加签记录 `TodoEvent` |
| `ReduceAuditAction.run()` | 每条被撤下记录 `ReduceAuditEvent` |
| `TransferAction.run()` | 当前记录 `DoneEvent` + 转交人新记录 `TodoEvent` |
| `DelegateAction.run()` | 当前记录 `DoneEvent` + 委托人新记录 `TodoEvent` |
| `EndNode.fillNewRecord()` | `FinishEvent`（流程正常完成） |
| `FlowSubProcessResultService.save()` | 子流程结果记录 `TodoEvent`（非抄送）或 `DoneEvent` |
| `FlowUrgeService.urge()` | 每条待办 `UrgeEvent` |
| `FlowRevokeService.revoke()` | 当前记录恢复待办 `TodoEvent` + 被撤销后置记录 `RevokeEvent` |
| `FlowDeleteService.delete()` | `DeleteEvent` |
| `FlowSubProcessResetService.reset()` | 被作废记录链逐条 `RevokeEvent` + 子流程重置 `SubProcessResetEvent`；重建实例经 `FlowCreateService` 推送各自的 `StartEvent` + `TodoEvent` |
| `FlowReissueService.reissue()` | 二次发起 `ReissueEvent` + 新流程经 `FlowCreateService` 推送的 `StartEvent` + `TodoEvent` |
| `FlowRecordSaveService.saveAll()` | 本次实际落库的每条记录 `SaveEvent`（结束节点虚拟记录不落库，不推送） |
| `FlowForceSyncService.forceSync()` | 每个被同步实例一条 `ForceSyncEvent`（旧 → 新运行时快照 id） |

> 事件在业务数据保存之后推送，且引入 starter 时会在**事务提交后**才投递给订阅方（见 4.5），保证订阅方回查到的记录已持久化。

### 保存事件订阅须知（issue #280）

`FlowRecordSaveEvent` 覆盖全部保存路径（`IRepositoryHolder.saveRecords` / `saveRecord` → `FlowRecordService` → `FlowRecordSaveService.saveAll()`），订阅方需注意：

- **粒度**：每条实际落库记录一个事件，与 `StartEvent` / `TodoEvent` 等保持一致；分区键为 `processId`；
- **频次**：一次业务操作可能多次保存（如审批通过时多次 `saveRecords`），同一流程会收到多条保存事件，建议按 `processId + recordId` 幂等；
- **已读回写**：首次查看流程详情时 `FlowDetailService` 会回写已读状态，同样会触发保存事件；
- **不区分操作类型**：保存事件不标明发起/审批/撤销等业务动作，需要区分时请结合 `StartEvent` / `DoneEvent` / `RevokeEvent` 等事件；
- **回滚不投递**：引入 starter 时由 `SpringFlowEventPublisher` 的 `afterCommit` 保证事务回滚不投递。

### 结束节点虚拟记录拦截

`PassAction` 会拦截**结束节点虚拟记录**的 `TodoEvent`（结束节点不持久化、`operatorId=-1`，并非真实业务待办），避免下游收到「已完成流程的待办」：

```java
flowEvents.stream()
        .filter(event -> !isEndNodeTodoEvent(event))
        .forEach(FlowEventPublisher::push);

private boolean isEndNodeTodoEvent(IFlowEvent event) {
    return event instanceof FlowRecordTodoEvent todoEvent
            && !todoEvent.getFlowRecord().isNotEndNode();
}
```

## 3. 订阅：实现 `IHandler<T>`

业务方实现 `IHandler<T extends IEvent>` 接口并注册为 Spring Bean，即可订阅对应事件。

```java
package com.codingapi.springboot.framework.event;

public interface IHandler<T extends IEvent> {
    default int order() { return 0; }        // 同事件多订阅排序，升序执行
    void handler(T event);
    default void error(Exception e) { throw e instanceof RuntimeException r ? r : new RuntimeException(e); }  // 默认重新抛出
}
```

### 订阅示例（催办通知）

`flow-engine-example/src/main/java/com/codingapi/example/handler/MyFlowRecordUrgeEventHandler.java`：

```java
package com.codingapi.example.handler;

import com.codingapi.flow.event.FlowRecordUrgeEvent;
import com.codingapi.springboot.framework.event.IHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MyFlowRecordUrgeEventHandler implements IHandler<FlowRecordUrgeEvent> {

    @Override
    public void handler(FlowRecordUrgeEvent event) {
        log.info("催办 event:{}", event);
    }
}
```

要点：

- **泛型决定订阅的事件类型**：`IHandler<FlowRecordUrgeEvent>` 只订阅催办事件；泛型为父类型/接口时可订阅其全部子类（`isAssignableFrom` 匹配）。
- **注册方式**：`@Component` 即可，Spring 启动时自动收集注入 `SpringDefaultEventHandler`。
- **排序**：同事件多个订阅按 `order()` 升序执行。
- **异常处理**：handler 抛异常后调用其 `error(e)`；默认 `error` 重新抛出，会阻止后续 handler 执行。单个订阅失败不阻止其他订阅（除非 error 回调抛出）。

## 4. 完整分发管道

引入 starter 时（默认）：

```
业务代码 → FlowEventPublisher.push(event)
  → SpringFlowEventPublisher.push
     → 有事务：登记 TransactionSynchronization#afterCommit（提交后才投递；回滚不投递）
     → 无事务：立即投递
        → 按 eventKey（默认 processId）散列到单线程分区（同流程串行、跨流程并行）
          → ApplicationContext.publishEvent(new DomainEvent(event, sync=true, traceId))
            → SpringDefaultEventHandler.dispatch（同步分支）
              → 在分区线程内按 order() 排序，按泛型匹配执行所有 IHandler
              → handler 异常仅记录日志，不阻塞同分区后续事件
```

回退路径（未注册发布器）：`EventPusher.push → DomainEventContext.push → ...` 与旧版本一致。

### 4.1 循环事件检测

- 同一 traceId 内，同类事件再次 push 会抛 `EventLoopException`（防止事件→动作→事件的无限循环）。
- 跳过检测：`EventPusher.push(event, true)`（引擎内部未使用，保留给特殊情况）。

### 4.2 异步线程池

- 异步事件由框架自建固定线程池执行（`Executors.newFixedThreadPool`），线程池大小来自 `FrameworkProperties.handlerThreadPoolSize`，**默认 20**。
- 配置项：`codingapi.framework.handler-thread-pool-size`（以实际 `FrameworkProperties` 前缀为准）。
- 注意：异步 ≠ Spring `@Async`，是框架自建线程池，事件回调内的事务边界需自行处理。

### 4.3 事务变体（可选）

配置 `codingapi.framework.event.transaction.enable=true` 时，框架改为装配 `SpringTransactionEventHandler`：使用 `@TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = true)`，在**事务提交后**才分发事件（无事务时 fallback 立即执行）；否则默认装配 `SpringDefaultEventHandler`（发布即分发）。

### 4.4 无 Spring 上下文时的行为

`DomainEventContext` 在 `ApplicationContext` 未初始化时（如纯单元测试）**静默丢弃事件**。

### 4.5 顺序与事务可见性保障（`SpringFlowEventPublisher`）

为解决「订阅方在事务提交前消费、同流程事件乱序」的问题（issue #274），starter 默认装配 `SpringFlowEventPublisher`：

- **提交后投递**：有活动事务时通过 `TransactionSynchronization#afterCommit` 投递，订阅方回查数据库一定能读到流程记录/待办/关系数据；事务回滚不投递。
- **按流程串行**：`IFlowEvent.eventKey()` 默认取 `processId`（子流程重置事件取主流程id），散列到固定的单线程分区（默认 4 个分区），同一流程严格按产生顺序执行，不同流程并行。
- **同步执行**：投递时使用 `DomainEvent(sync=true)`，handler 在分区线程内执行完毕，避免再次落入 20 线程池导致乱序。
- **异常隔离**：单个 handler 异常只记录日志，不阻塞同分区后续事件；**注意**：异常不会再回传给业务线程（旧版本异步路径同样不会）。
- **线程模型**：`flow-event-dispatch-{分区}-{序号}` 守护线程；应用关闭时 `destroy()` 注销发布器并停止分区线程。
- **配置**：`codingapi.flow.event.ordered=false` 可整体关闭（回退为直接 `EventPusher.push`）。

**尚未覆盖（见 issue #274 阶段二）**：事件未持久化，进程崩溃或停机瞬间尚未投递的事件会丢失；重试目前仅有单次执行 + 日志。后续将引入 `t_flow_event_outbox`（与业务同事务落库 + 定时补偿重试 + 死信），实现「至少一次」，届时订阅方需按 `processId + eventType + recordId` 做幂等。

## 5. 通知/消息扩展点

引擎**不提供**任何消息发送/桥接抽象。与「通知」相关的能力：

- **抄送节点**（`NotifyNode`，`NodeType.NOTIFY`）：生成抄送记录（`flowRecord.notifyRecord(session)`），引擎推送 `FlowRecordDoneEvent`（抄送记录不产生待办事件）。
- **催办**：`FlowUrgeService` + `FlowRecordUrgeEvent`，通知发送由订阅方实现。
- **消息推送**（站内信/IM/邮件等）：自行实现 `IHandler<FlowRecordXxxEvent>`，在 `handler` 中对接自己的消息服务。

## 6. Mock 模式标记

- 事件携带 `mock` 标记：有 session 的场景用 `session.isMock()`（等价于 `repositoryHolder instanceof MockRepositoryHolder`）；无 session 的服务（`FlowDeleteService`/`FlowUrgeService`/`FlowRevokeService`/`FlowSubProcessResetService`）直接用 `repositoryHolder instanceof MockRepositoryHolder`。
- 订阅方可通过 `event.isMock()` 区分测试/演示流量与生产流量（例如不发送真实消息）。