---
name: flow-engine-framework/flow-precheck
module: flow-engine-framework
description: 下一节点审批人预检能力，提交前预测直接下一节点的人员来源并返回可选范围与提示文案
status: 已实现
scope: 后端
source: 项目自有
import: "com.codingapi.flow:flow-engine-framework"
symbols:
  - FlowPrecheckService
  - FlowPrecheckRequest
  - PrecheckNode
---

## 解决什么问题

流程在提交时才执行下一节点的取人脚本，脚本取不到人时若走异常跳转（历史默认回退到开始节点），发起人会看到「提交成功」而实际流程原地未动。预检把这件事提前暴露：

- **提前告知**：提交前返回直接下一节点的人员来源、是否已确定、还需谁选；
- **区分语义**：`SCRIPT`（脚本解析）与 `INITIATOR_SELECT` / `APPROVER_SELECT`（设定模式）返回不同结构，设定模式返回可选范围而不是空列表；
- **透传异常提示**：异常处理配置为 `prompt` 时把流程配置的文案带回，由业务层决定如何展示；
- **只读**：不生成记录、待办、分配关系，不推送事件，人员为空也不抛业务异常。

## 如何使用

### 核心组件

| 组件 | 职责 |
|------|------|
| `FlowService#precheck(FlowPrecheckRequest)` | 服务入口，清理线程缓存后委派给 `FlowPrecheckService` |
| `FlowPrecheckService` | 构建只读会话、匹配直接下一节点、逐节点解析人员来源 |
| `FlowPrecheckRequest` | 入参：发起场景传 `workCode`，审批场景传 `recordId`，可带 `formData` / `actionId` / `operatorId` |
| `PrecheckNode` | 出参：`nodeId` / `nodeName` / `nodeType` / `selectType` / `resolved` / `operators` / `candidates` / `maxOperatorCount` / `selectable` / `error` / `message` |

### REST 端点

`POST /api/cmd/record/precheck`（`flow-engine-starter-api`，返回 `MultiResponse<PrecheckNode>`）

### 返回语义

| `selectType` | `resolved` | `candidates` | 含义 |
|---|---|---|---|
| `SCRIPT` | `true` | 空 | 取人脚本已解析出人员，`operators` 有值 |
| `SCRIPT` | `false` | 空 | 脚本未取到人，`message` 透传异常提示文案（若配置为 `prompt`） |
| `INITIATOR_SELECT` / `APPROVER_SELECT` | `false` | 可选范围，空表示不限 | 需用户为该节点指定审批人，`selectable=true` |

### 使用实例

```java
// 发起场景：提交前预检下一节点
FlowPrecheckRequest request = new FlowPrecheckRequest();
request.setWorkCode("leave-request");
request.setOperatorId(currentUserId);
request.setFormData(formData);
request.setActionId(actionId);
List<PrecheckNode> nodes = flowService.precheck(request);

for (PrecheckNode node : nodes) {
    if (node.isSelectable() && !node.isResolved()) {
        // 需要用户选择审批人，用 node.getCandidates() 渲染选择器
    } else if (node.getMessage() != null) {
        // 展示异常提示，阻断提交
    }
}
```

## 关键实现

- 复用 `FlowSession#matchNextNodes()`，只预测**直接下一节点**，不做全链路递归；
- 发起场景会话与 `FlowCreateService` 同口径构建，但运行时快照不存在时 `new WorkflowRuntime(workflow)` 就地构造，**不落库**；
- 审批场景通过 `workflow.strategyManager().verifyOperator` 与 `OperatorIdentityGuard` 校验权限，避免越权读取下游人员；
- 单节点脚本异常被捕获为 `error=true` + `message`，不中断其余节点，也不向调用方抛业务异常。

## 相关文件

- `flow-engine-framework/src/main/java/com/codingapi/flow/service/impl/FlowPrecheckService.java`
- `flow-engine-framework/src/main/java/com/codingapi/flow/pojo/request/FlowPrecheckRequest.java`
- `flow-engine-framework/src/main/java/com/codingapi/flow/pojo/response/PrecheckNode.java`
- `flow-engine-starter-api/src/main/java/com/codingapi/flow/api/controller/FlowRecordController.java`
- 测试：`flow-engine-framework/src/test/java/com/codingapi/flow/service/FlowPrecheckServiceTest.java`
