---
name: flow-engine-framework/flow-service
module: flow-engine-framework
description: 流程服务层，封装流程的创建、审批、撤销、催办等核心业务操作
status: 已实现
scope: 后端
source: 项目自有
import: "com.codingapi.flow:flow-engine-framework"
symbols:
  - FlowService
  - WorkflowService
  - FlowRecordService
  - FlowRecordSaveService
  - FlowActionService
  - FlowActionPrecheckService
  - FlowActionSessionLoader
  - FlowActionSessionContext
  - FlowCreateService
  - FlowDelayTriggerService
  - FlowDetailService
  - FlowProcessNodeService
  - FlowRevokeService
  - FlowUrgeService
  - FlowDeleteService
  - FlowSubProcessResetService
  - FlowSubProcessResultService
  - FlowReissueService
  - FlowForceSyncService
  - SubProcessSessionFactory
  - OperatorAssignmentService
  - WorkflowGroovyScriptUtils
content_hash: 48847288af1a4551b8327e398d01a8ec4de643dce1c049b90dcdc8ad0134df3b
---

## 解决什么问题

提供流程引擎的业务服务层，将复杂的流程操作封装为高内聚的服务接口，解决以下问题：

- **流程操作入口**：`FlowService` 作为流程审批操作的统一入口，支持创建、审批、预检、撤销、删除、催办、子流程重置、二次发起、强制同步
- **流程设计管理**：`WorkflowService` 管理流程定义的 CRUD 和版本操作
- **职责分离**：每种操作由独立的 Service 实现（如 `FlowActionService`、`FlowCreateService`），保持单一职责
- **线程安全**：每次操作前通过 `FlowOperatorLocalThreadCache.clear()` 与 `FlowRuntimeScriptLocalCache.clear()` 清理线程缓存

## 如何使用

### FlowService — 流程审批入口

| 方法 | 说明 |
|------|------|
| `create(FlowCreateRequest)` | 创建流程实例，返回流程 ID |
| `action(FlowActionRequest)` | 执行审批动作（通过/驳回/转办等） |
| `precheck(FlowActionPrecheckRequest)` | 动作只读预检：按 `FlowSessionVerifyScope.PRECHECK` 口径返回每条记录本次提交的人工分支/下游审批人设定需求（REST 端点 `POST /api/cmd/record/precheck`），不落库、不推进、不产生事件 |
| `revoke(FlowRevokeRequest)` | 撤销流程 |
| `delete(FlowDeleteRequest)` | 作废尚未流转（位于开始节点且无后续记录）的流程实例 |
| `urge(FlowUrgeRequest)` | 催办 |
| `detail(FlowDetailRequest)` | 查询流程详情 |
| `processNodes(FlowProcessNodeRequest)` | 查询流程节点记录 |
| `resetSubProcess(FlowSubProcessResetRequest)` | 子流程数据重置（独立接口，REST 端点 `POST /api/cmd/record/subProcess/reset`） |
| `reissue(FlowReissueRequest)` | 已完成流程二次发起（仅流程管理员，REST 端点 `POST /api/cmd/record/reissue`），返回新流程记录 id |
| `forceSync(FlowForceSyncRequest)` | 运行中实例强制同步最新流程设计（REST 端点 `POST /api/cmd/record/forceSync`），返回每个实例的同步结果 |

### WorkflowService — 流程设计管理

| 方法 | 说明 |
|------|------|
| `saveWorkflow(...)` | 保存流程定义 |
| `importWorkflow(...)` | 导入流程定义 |
| 版本管理 | 启用/禁用版本 |

### 内部服务分工

| 服务 | 职责 |
|------|------|
| `FlowCreateService` | 创建流程实例，初始化节点和记录 |
| `FlowActionService` | 执行审批动作，驱动流程流转 |
| `FlowActionPrecheckService` | 动作只读预检：按 `FlowSessionVerifyScope.PRECHECK` 校验（跳过意见/签名必填，保留业务表单等校验），与 `PassAction` 共用 `PassActionConfirmationResolver` / `ActionConfirmation` 计算人工分支与下游审批人设定需求；对静态可确定为 `PASS` 的 `CustomAction` 对齐实际执行语义，无法静态判定时返回 `confirmationUndetermined: true`；严格只读（不调用 `OperatorAssignmentService.assign`） |
| `FlowActionSessionLoader` | 动作会话装载器（唯一真源）：`FlowActionService` 与 `FlowActionPrecheckService` 共用操作人加载、记录/权限/节点/动作校验、表单与 `FlowAdvice.from` 转换及 `FlowSession` 创建 |
| `FlowActionSessionContext` | 装载后的会话上下文（含 `flowRecord` / `flowAction` / `flowAdvice` / `flowSession` 与 `verifySession()` / `verifySession(FlowSessionVerifyScope)` / `verifySession(FlowSessionVerifyScope, IFlowAction)`） |
| `FlowRevokeService` | 撤销流程实例 |
| `FlowDeleteService` | 作废尚未流转的流程实例 |
| `FlowDetailService` | 查询流程详情和当前状态 |
| `FlowProcessNodeService` | 查询流程节点执行记录 |
| `FlowDelayTriggerService` | 处理延迟触发任务 |
| `FlowUrgeService` | 处理催办逻辑 |
| `FlowRecordSaveService` | 保存流程记录和待办合并关系，并按实际落库记录推送 `FlowRecordSaveEvent` |
| `FlowSubProcessResetService` | 子流程数据重置（旧聚合组作废、实例继承/重建） |
| `FlowSubProcessResultService` | 子流程完成后回写父流程并生成待办/已办 |
| `FlowReissueService` | 已完成流程二次发起：复制源流程表单与人员设定，新流程停在开始节点 |
| `FlowForceSyncService` | 运行中实例强制同步最新流程设计：校验结构一致性后换绑运行时快照 |
| `SubProcessSessionFactory` | 子流程会话构建（按聚合组/实例定位记录） |
| `OperatorAssignmentService` | 操作者分配服务（实例对象，构造注入 `FlowSession`，提供 `hasAssignment` / `assign`） |

## 使用实例

```java
// 通过 Spring 注入获取 FlowService
@Autowired
private FlowService flowService;

// 1. 创建流程
FlowCreateRequest createRequest = new FlowCreateRequest();
createRequest.setWorkCode("leave-request");
createRequest.setOperatorId(userId);
long flowId = flowService.create(createRequest);

// 2. 审批通过
FlowActionRequest actionRequest = new FlowActionRequest();
actionRequest.setRecordId(flowId);
actionRequest.setFormData(Map.of("days", 3));
actionRequest.setAdvice(new FlowAdviceBody("PASS", userId)); // 动作类型与操作人经 advice 传入
ActionResponse response = flowService.action(actionRequest);

// 3. 撤销流程
FlowRevokeRequest revokeRequest = new FlowRevokeRequest();
revokeRequest.setRecordId(flowId);
revokeRequest.setOperatorId(userId);
flowService.revoke(revokeRequest);

// 4. 查询流程详情
FlowDetailRequest detailRequest = new FlowDetailRequest();
detailRequest.setId(String.valueOf(flowId));
detailRequest.setOperatorId(userId);
FlowContent content = flowService.detail(detailRequest);
```
