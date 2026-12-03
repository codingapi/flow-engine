---
name: flow-engine-framework/operator-assignment
module: flow-engine-framework
description: 操作人分配能力，支持发起人/审批人设定的分配校验与落库（含身份）
status: 已实现
scope: 后端
source: 项目自有
import: "com.codingapi.flow:flow-engine-framework"
symbols:
  - OperatorAssignmentService
  - OperatorSelections
  - FlowOperatorAssignmentRepository
content_hash: f502894911c6aa57e630d8ae047de982d1b7833e635de334e5abafb33b73a48e
---

## 解决什么问题

提供操作人分配（发起人设定 / 审批人设定）的校验与持久化能力：

- **已设定判定**：`hasAssignment(nodeId)` 汇总三种来源（本次意见的 `operatorSelectMap`、本次意见的 `operatorSelectOperators`、此前已落库的分配），避免流程在开始节点反复要求选人
- **范围与人数校验**：所选人数超过 `maxOperatorCount` 抛 `FlowValidationException.operatorCountExceeded`；目标节点配置了可选人员范围时，越界抛 `operatorOutOfRange`（范围按人员 id 判定，不区分身份）
- **分配落库**：按流程实例与节点保存选定的参与人（人员 id + 身份）
- **幂等保存**：同一节点重复设定时覆盖旧分配
- **两种表达形式的优先级**：`OperatorSelections` 收口「携带身份的分配优先于仅人员 id 的分配」，调用方不再各自写 `if (keys != null) ...`

## 如何使用

### 核心组件

| 组件 | 职责 |
|------|------|
| `OperatorAssignmentService` | 实例对象（构造注入 `FlowSession`），提供 `hasAssignment(nodeId)` 与 `assign(processId, selections)` |
| `OperatorSelections` | 操作人选择集合（节点 id → `List<OperatorKey>`），`of(byOperators, byOperatorIds)` 归并两种请求表达 |
| `FlowOperatorAssignmentRepository` | 分配仓储：`save` / `findOperatorIds`（仅人员）+ `saveOperators` / `findOperators`（含身份，default 退化） |
| `IRepositoryHolder` | 对外业务方法：`saveOperatorAssignments(processId, nodeId, List<OperatorKey>)` / `findAssignedOperators(processId, nodeId)` |

### 校验规则

- 选择集合为空时直接返回，不做处理
- 同一人员的两个身份是两项参与人，不去重合并；完全相同的 `(人员id, 身份)` 才去重
- 人数上限：`maxOperatorCount >= 0` 时校验，`-1` 表示不限制
- 范围校验：`node.strategyManager().loadOperatorRange(session)` 为空表示不限范围；非空时按 `operatorId` 判定是否在范围内

## 使用实例

```java
// 发起路径（FlowCreateService）：请求字段 → 选择集合
OperatorSelections selections = OperatorSelections.of(
        request.getOperatorSelectOperators(),   // Map<String, List<OperatorKey>>，优先
        request.getOperatorSelectMap());        // Map<String, List<Long>>，按默认身份
new OperatorAssignmentService(session).assign(processId, selections);

// 办理路径（FlowActionService）：选择集合来自本次审批意见
new OperatorAssignmentService(session).assign(flowRecord.getProcessId(),
        OperatorSelections.of(advice.getOperatorSelectOperators(), advice.getOperatorSelectMap()));

// 判定节点是否已设定（PassAction / InitiatorSelectNodeService）
boolean assigned = new OperatorAssignmentService(flowSession).hasAssignment(node.getId());
```

> 该类在 issue #311 P4 由「静态工具类 + `validateAndSave(baseSession, processId, operatorSelectMap)`」改为构造注入的对象：
> 会话是它唯一的依赖，`processId` 与选择集合随调用传入。旧写法已不存在。
