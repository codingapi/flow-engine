# 流程默认脚本（Groovy 脚本机制）

流程引擎的节点行为、动作行为、操作人加载等大量能力通过 **Groovy 脚本**表达。本文档介绍脚本的类型、执行上下文 API、默认脚本、以及如何替换默认脚本。

> **issue #316 起**：流程定义的 `script` 字段是**不透明引用**，framework 不依赖任何脚本引擎。
> 默认 key 模式下引用仍是 18 位动态生成的 key 并固化进运行时快照；
> 设置 `flow.script.ref-mode=inline` 时引用即脚本正文，不落脚本库、不生成快照。
> 详见本文第 4、6 节与 `README.md` 的「脚本引用形态」。

## 1. 脚本类型总览（12 种）

脚本由 `FlowGroovyScriptFactory`（`flow-engine-starter-infra/flow-engine-starter-infra-groovy/.../factory/FlowGroovyScriptFactory.java`）创建；framework 主源码不再包含该工厂。每种脚本有固定的 `typeOne`（恒为 `"flow"`）、`typeTwo`（脚本类型标识）、返回类型与请求对象：

| 脚本类型（typeTwo） | 工厂方法 | returnType | 请求对象 | 所在包装类 |
|---|---|---|---|---|
| `router-script` | `createRouterScript` | `String` | `GroovyScriptRequest` | `RouterNodeScript` |
| `node-title` | `createNodeTitleScript` | `String` | `GroovyScriptRequest` | `NodeTitleScript` |
| `condition` | `createConditionScript` | `Boolean` | `GroovyScriptRequest` | `ConditionScript` |
| `trigger` | `createTriggerScript` | `Void` | `GroovyScriptRequest` | `TriggerScript` |
| `sub-process` | `createSubProcessScript` | `Object` | `GroovyScriptRequest` | `SubProcessScript` |
| `sub-process-result` | `createSubProcessResultScript` | `Boolean` | `GroovyScriptRequest` | `SubProcessResultScript` |
| `operator-load` | `createOperatorLoadScript` | `List` | `GroovyScriptRequest` | `OperatorLoadScript` |
| `operator-match` | `createOperatorMatchScript` | `Boolean` | **`GroovyWorkflowRequest`** | `OperatorMatchScript` |
| `error-trigger` | `createErrorTriggerScript` | `Object` | `GroovyScriptRequest` | `ErrorTriggerScript` |
| `action-display` | `createActionDisplayScript` | `Boolean` | `GroovyScriptRequest` | `ActionDisplayScript` |
| `action-custom` | `createActionCustomScript` | `String` | `GroovyScriptRequest` | `ActionCustomScript` |
| `action-reject` | `createActionRejectScript` | `String` | `GroovyScriptRequest` | `ActionRejectScript` |

所有脚本的 `method` 均为 `"run"`，`binds` 均为 `{ "$bind": GroovyScriptBind.class }`。

### 脚本在引擎中的使用位置

| 脚本 | 用途 | 使用位置 |
|---|---|---|
| `RouterNodeScript` | 路由节点选择下一节点（返回目标 nodeId） | `RouterStrategy` |
| `NodeTitleScript` | 生成节点标题（待办标题） | `NodeTitleStrategy`（`NodeStrategyManager.generateTitle`） |
| `ConditionScript` | 条件分支判断（返回 true/false） | `ConditionBranchNode`、`InclusiveBranchNode` |
| `TriggerScript` | 触发节点执行副作用（忽略返回值） | `TriggerStrategy` |
| `SubProcessScript` | 生成子流程发起请求（返回 `FlowCreateRequest` 或集合） | `SubProcessStrategy` |
| `SubProcessResultScript` | 判定子流程是否全部结束 | `SubProcessStrategy` |
| `OperatorLoadScript` | 加载节点操作人（返回 `List<Long>` / `List<OperatorKey>` / `List<IFlowOperator>`，可混用，见下） | `OperatorLoadStrategy` |
| `OperatorMatchScript` | 校验发起人是否允许发起流程 | `Workflow.matchCreatedOperator` |
| `ErrorTriggerScript` | 匹配不到操作人时的兜底（跳节点 / 兜底操作人） | `ErrorTriggerStrategy` |
| `ActionDisplayScript` | 控制动作是否展示 | `ActionDisplay.show` |
| `ActionCustomScript` | 自定义动作类型（返回 `SAVE/PASS/REJECT/ADD_AUDIT/REDUCE_AUDIT/DELEGATE/RETURN/TRANSFER`；返回 `REDUCE_AUDIT` 时需同时提供 `advice.forwardOperatorIds`） | `CustomAction` |
| `ActionRejectScript` | 拒绝动作的目标（返回节点 id 或 `TERMINATE`） | `RejectAction` |

## 2. 脚本执行上下文

### 2.1 `GroovyScriptRequest`（运行期请求对象）

文件：`flow-engine-framework/.../script/request/GroovyScriptRequest.java`

构造：`new GroovyScriptRequest(FlowSession session)`，从会话提取完整上下文。`@ScriptFunction` 暴露的方法（脚本内可直接调用）：

**流程信息**

```groovy
request.getWorkflowId()          // 流程 id
request.getWorkflowTitle()       // 流程标题
request.getWorkflowCode()        // 流程编码
request.getNodeId() / getNodeName() / getNodeType()   // 当前节点
```

**表单数据**

```groovy
request.getFormData()                       // Map<String,Object> 全部表单值
request.getFormData("fieldCode")            // 单字段值
request.resetFormData(Map)                  // 覆盖表单数据
request.getSubFormData("subFormCode")       // List<Map<String,Object>> 子表单数据
```

**操作人信息**

```groovy
request.getCreatedOperator() / getCreatedOperatorId() / getCreatedOperatorName()   // 流程创建者
request.getSubmitOperator() / getSubmitOperatorId() / getSubmitOperatorName()     // 流程提交人
request.getCurrentOperator() / getCurrentOperatorId() / getCurrentOperatorName()  // 当前审批人
request.findPreviousNodeOperatorIds()       // List<Long> 上一节点实际审批人 id（排除自动办结）
request.findPreviousNodeOperators()         // List<IFlowOperator> 上一节点实际审批人（含身份）

// 身份（issue #288 / #303）
request.getCreatedOperatorIdentity()        // 创建者身份（空串 = 默认身份）
request.getCurrentOperatorIdentity()        // 当前操作者身份
request.getSubmitOperatorIdentity()         // 提交人身份
request.getCreatedOperatorKey()             // OperatorKey（人员 + 身份）
request.getCurrentOperatorKey()
request.getSubmitOperatorKey()
```

**节点与流程控制**

```groovy
request.getNode("nodeId")                   // 按 id 取节点
request.getCurrentNode()                    // 当前节点
request.getStartNode()                      // 开始节点
request.isFlowManager()                     // 当前操作人是否流程管理员
request.isMock()                            // 是否 Mock 模式
request.getCurrentAction()                  // 当前动作
```

**子流程**

```groovy
request.findSubProcessRecords("subProcessNodeId")   // List<FlowRecord> 子流程记录
request.getSubProcessTotal()                        // 子流程总数
request.getCurrentSubProcessRecord()                // 当前子流程记录
```

**发起请求构建（供 SubProcessScript 使用）**

```groovy
request.toCreateRequest()                          // 用当前流程 code + 当前操作人 + 开始节点 SAVE 动作
request.toCreateRequest("workCode", operatorId, "actionId", "formDataJson")
request.toCreateRequest("workCode", operatorId, "actionId", formDataMap)
```

### 2.2 `GroovyScriptBind`（$bind 绑定对象）

文件：`flow-engine-framework/.../script/request/GroovyScriptBind.java`

脚本内通过 `$bind` 访问引擎外部资源：

```groovy
$bind.getBean(MyService.class)                      // 获取 Spring Bean 实例
$bind.getBean("beanName", MyService.class)
$bind.getBeans(MyService.class)                     // 获取全部实现
$bind.getRecordById(recordId)                       // 按 id 获取流程记录 FlowRecord
$bind.getOperatorById(userId)                       // 获取操作人（默认身份）
$bind.getOperatorByIdentity(userId, identity)       // 按身份回查操作人（issue #288）
$bind.getOperatorKey(userId, identity)              // 只构造 OperatorKey，不回查（issue #303）
$bind.findOperatorsByIds([1L, 2L, 3L])              // 批量获取操作人
```

`$bind` 的后端是 `FlowScriptContext` 单例，其 `IBeanFactory` 由 starter 的 `FlowScriptContextRegister` 注入（转发到 Spring 容器）。

### 2.3 取人脚本（`OperatorLoadScript`）的返回形态

取人脚本允许三种返回形态，并可在同一列表中混用（逐元素判定，由 `OperatorScriptResultResolver` 统一解析）：

| 形态 | 示例 | 身份来源 | 是否回查 |
|------|------|----------|----------|
| `List<Long>` | `return [1, 2]` | 默认身份 | 是（按默认身份批量） |
| `List<OperatorKey>` | `return [request.getCreatedOperatorKey()]` | `OperatorKey.identity()` | 是（按身份分组批量） |
| `List<IFlowOperator>` | `return [$bind.getOperatorByIdentity(2, 'department1')]` | 对象自带 `getIdentity()` | 否，直接采用 |

约定：

- 顶层可写单值（`return request.getCreatedOperatorId()`），按单元素处理；
- 非正数人员 id（存量脚本用 `[-1]` 表示「无审批人」）会被跳过，不抛异常；
- 其他非法元素抛 `FlowValidationException`，消息带脚本类型、元素类型与元素内容；
- 默认模板为 `return [request.getCreatedOperatorKey()]`（创建者以发起身份参与）；
  存量流程定义里的旧脚本 `return [request.getCreatedOperatorId()]` 行为不变，仍落默认身份。

详见 [多身份参与](./operator-identity.md) 3.4。

### 2.4 `GroovyWorkflowRequest`（发起匹配请求）

文件：`flow-engine-framework/.../script/request/GroovyWorkflowRequest.java`

仅用于 `OperatorMatchScript`（流程创建者校验）：

```groovy
request.getCurrentOperator()    // 发起人 IFlowOperator
request.getWorkflow()           // Workflow 对象（可访问 form/nodes 等）
```

## 3. 默认脚本（`ScriptDefaultConstants`）

文件：`flow-engine-framework/.../script/ScriptDefaultConstants.java`，定义 12 个默认脚本内容常量。每个脚本约定首行 `// @SCRIPT_TITLE <标题>`，可选第二行 `// @SCRIPT_META <JSON>`（供前端设计器解析）。

| 常量 | 标题 | META | 默认脚本 |
|---|---|---|---|
| `SCRIPT_DEFAULT_ACTION_CUSTOM` | 默认条件 触发通过 | `{"trigger":"PASS"}` | `def run(request){ return 'PASS'; }` |
| `SCRIPT_DEFAULT_ACTION_DISPLAY` | 默认显示 | — | `def run(request){ return true; }` |
| `SCRIPT_DEFAULT_ACTION_REJECT` | 返回开始节点 | `{"type":"START"}` | `def run(request){ return request.getStartNode().getId(); }` |
| `SCRIPT_DEFAULT_CONDITION` | 默认条件（允许执行） | — | `def run(request){ return true; }` |
| `SCRIPT_DEFAULT_ERROR_TRIGGER` | 异常提示 | `{"type":"prompt"}` | `def run(request){ return [type:'prompt', message:'流程未匹配到审批人，无法继续处理，请联系流程管理员'] }` |
| `SCRIPT_DEFAULT_NODE_TITLE` | 你有一条待办 | — | `def run(request){ return '你有一条待办' }` |
| `SCRIPT_DEFAULT_OPERATOR_LOAD` | 流程创建者 | `{"type":"creator"}` | `def run(request){ return [request.getCreatedOperatorKey()] }` |
| `SCRIPT_DEFAULT_OPERATOR_MATCH` | 任意用户 | `{"type":"any"}` | `def run(request){ return true }` |
| `SCRIPT_DEFAULT_ROUTER` | 发起节点 | `{"node":"START"}` | `def run(request){ return request.getStartNode().getId(); }` |
| `SCRIPT_DEFAULT_SUB_PROCESS` | 创建当前流程 | — | `def run(request){ return request.toCreateRequest() }` |
| `SCRIPT_DEFAULT_SUB_PROCESS_RESULT` | 全部子流程结束后继续 | — | `def run(request){ return request.findSubProcessRecords(request.getCurrentNode().getId()).size() == request.getSubProcessTotal(); }` |
| `SCRIPT_DEFAULT_TRIGGER` | 示例触发节点（打印触发日志） | — | `def run(request){ print('hello trigger node.\n'); }` |

## 4. 脚本注册与生命周期

### 4.1 脚本对象（`GroovyScript`）

来自外部依赖 `com.codingapi.springboot:springboot-starter-script:17.3.1`。构造方式：

```java
GroovyScript groovyScript = GroovyScript.builder(key)
        .script(scriptContent)
        .method("run")
        .returnType(String.class)
        .typeOne("flow")
        .typeTwo("router-script")
        .binds(Map.of("$bind", GroovyScriptBind.class))
        .requests(Map.of("request", GroovyScriptRequest.class))
        .build();
```

### 4.2 生命周期（由 `IScriptEditor` 决定）

> issue #316 起，framework 不再生成脚本 key。流程定义的 `script` 字段是**不透明引用**，
> 由 `@FlowScriptRef` 标记、`ScriptRefScanner` 扫描；保存、版本隔离、删除交给 `IScriptEditor`。

- **key 模式（默认）**：`KeyModeScriptGatewayProvider` 沿用「工厂创建临时脚本 → 保存流程时正式落库 → 版本创建时复制为新 key」的既有流程，表名与脚本 key 不变。
- **inline 模式**（`flow.script.ref-mode=inline`）：引用即脚本正文，`onSave` / `onVersionCopy` / `onDelete` / `onImport` 为空操作，不产生 key、不访问脚本仓储。
- **扫描**：framework 自有的 `ScriptRefScanner.scan(workflow)`，替代外部 `GroovyScriptAnnotationScannerUtils`。
- **保存 / 版本隔离 / 删除**：`WorkflowGroovyScriptUtils` 只做扫描与引用回写，实际行为由端口实现决定。

### 4.3 运行时快照隔离（关键机制）

- 流程发起时 `WorkflowRuntime` 构造器执行 `snapshotScripts()`，把流程全部脚本内容固化为 `Map<key, 内容>` 存入 `WorkflowRuntime.scripts`。
- 引擎各入口（`FlowCreateService`/`FlowActionService`/……）把快照写入 `FlowRuntimeScriptLocalCache`（ThreadLocal）。
- `FlowScriptRuntimeContext.getGroovyScript(key)` 在运行态用**快照内容**重建独立 `GroovyScript`，而编译缓存以脚本内容 SHA256 为键 —— 因此**设计期修改脚本不会影响在途流程**。

### 4.4 脚本仓储（默认提供，可替换）

`flow-engine-starter-infra-groovy` 已迁入三类脚本持久化（3 实体 / 3 JPA 仓储 / 3 实现 / 3 转换器），
表名 `t_groovy_script`、`t_groovy_script_temp`、`t_node_view_javascript` 不变，由 `AutoConfiguration`
以 `@ConditionalOnMissingBean` 装配；接入方提供同类型 Bean 时默认实现让位。
`flow-engine-example` 不再需要复制这些类。

inline 模式下这些仓储不会被访问：脚本正文直接保存在流程定义中。

## 5. 替换默认脚本

### 5.1 全局替换（`IScriptRegistry`）

实现 `IScriptRegistry` 接口并注册到单例，即可替换**全部默认脚本**（未配置脚本时使用你提供的默认值）：

```java
public class CustomScriptRegistry implements IScriptRegistry {
    @Override public String getRouterScript() { /* 返回 key 或 null */ }
    @Override public String getNodeTitleScript() { return null; }
    // ... 12 个方法全部实现（返回 null 表示无默认脚本）
}

// 启动时注册
ScriptRegistryContext.getInstance().setRegistry(new CustomScriptRegistry());
```

接口定义（`flow-engine-framework/.../script/registry/IScriptRegistry.java`）：

```java
public interface IScriptRegistry {
    String getRouterScript();
    String getNodeTitleScript();
    String getConditionScript();
    String getTriggerScript();
    String getSubProcessScript();
    default String getSubProcessResultScript() { return getConditionScript(); }
    String getOperatorLoadScript();
    String getOperatorMatchScript();
    String getErrorTriggerScript();
    String getActionCustomScript();
    String getActionDisplayScript();
    String getActionRejectScript();
}
```

默认实现 `DefaultScriptRegistry.getXxxScript()` 直接返回 `ScriptDefaultConstants` 中的脚本文本作为引用；是否转换为 key 由 `IScriptEditor` 实现决定（inline 模式原样保留正文）。

### 5.2 单流程配置（`@GroovyScript` 字段）

每个节点的策略/动作对象中的脚本字段（如 `OperatorLoadStrategy.operatorLoadScript`）本身就是 `@GroovyScript` 标记的字符串字段，通过设计器或编程式构建写入具体的脚本 key 即可实现单流程定制。

## 6. 脚本执行引擎（`infra-groovy`）

`flow-engine-framework` 主源码**不依赖** `springboot-starter-script`；该依赖仅为 test scope，
用于集成测试的真实引擎，发布产物与下游依赖中不含脚本框架（由 `FrameworkScriptDependencyTest` 守护）。

执行与解析统一经 `com.codingapi.flow.gateway` 的三个端口，装配入口 `FlowScriptGatewayContext`：

| 端口 | key 模式 | inline 模式 |
|---|---|---|
| `IScriptExecutor` | 按 key 从 `GroovyScriptCacheContext` 取脚本执行 | 按正文直接编译执行 |
| `IScriptResolver` | 正文来自缓存 / 仓储，生成运行时快照 | 正文即引用，快照为空 |
| `IScriptEditor` | 临时脚本落库、版本复制新 key | 全部空操作 |

- 编译 / 执行：`GroovyScriptRuntime`（`GroovyShell` + 按内容 SHA256 键控的 LRU 编译缓存）。
- 临时脚本缓存：`TempGroovyScriptContext`（key 模式使用）。
- 运行时快照：`WorkflowRuntime` 通过 `IScriptResolver#snapshot` 生成；`FlowRuntimeScriptLocalCache` 的 ThreadLocal 读写仍属 framework。
- 既有 REST `/api/groovy-script/*` 与 `/api/cmd/node-view/*` 保留兼容；前端模式由应用侧通过 `configureScriptReference({ mode })` 注入，不做后端探测。

## 7. 脚本辅助工具

`GroovyScriptUtils`（`flow-engine-framework/.../script/utils/GroovyScriptUtils.java`）：

```java
clearComments(String script)     // 去除 // 单行注释后 trim
getReturnScript(String script)   // 提取 def run(...) 中的 return 表达式（供 ActionCustomScript.getTriggerType 静态解析触发类型）
```

`ActionCustomScript.getTriggerType()` 不执行脚本，直接静态解析脚本里的 return 字面量得到动作触发类型。