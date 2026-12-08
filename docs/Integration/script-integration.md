> 模块：flow-engine-framework · 范围：流程 12 类 Groovy 脚本的 REF 模型、执行上下文、默认脚本、持久化与迁移 · 前置：无

流程引擎的节点行为、动作行为、操作人加载等能力通过 **Groovy 脚本**表达。脚本在业务对象上是 `FlowScriptRef`（key + content，框架自有契约），流程定义落库时只写 key，正文统一存 `t_script_key`；设计器/前端拿到 `{key, content}`。脚本的方法名、返回类型、绑定与请求对象由 `FlowScriptTypes` 的元数据定义，不再寄生在脚本行上。

## 1. 脚本类型总览

类型定义在 `flow-engine-framework/.../script/ref/FlowScriptTypes.java`。`metaType` 与历史 `type_one='flow'` + `type_two` 对齐，统一为 `flow.<typeTwo>`；迁移 SQL 可直接用 `CONCAT('flow.', type_two)` 回填。

| `metaType` | returnType | 请求对象 | 包装类 |
|---|---|---|---|
| `flow.router-script` | `String` | `GroovyScriptRequest` | `RouterNodeScript` |
| `flow.node-title` | `String` | `GroovyScriptRequest` | `NodeTitleScript` |
| `flow.condition` | `Boolean` | `GroovyScriptRequest` | `ConditionScript` |
| `flow.trigger` | `Void` | `GroovyScriptRequest` | `TriggerScript` |
| `flow.sub-process` | `Object` | `GroovyScriptRequest` | `SubProcessScript` |
| `flow.sub-process-result` | `Boolean` | `GroovyScriptRequest` | `SubProcessResultScript` |
| `flow.operator-load` | `List` | `GroovyScriptRequest` | `OperatorLoadScript` |
| `flow.operator-match` | `Boolean` | `GroovyWorkflowRequest` | `OperatorMatchScript` |
| `flow.error-trigger` | `Object` | `GroovyScriptRequest` | `ErrorTriggerScript` |
| `flow.action-display` | `Boolean` | `GroovyScriptRequest` | `ActionDisplayScript` |
| `flow.action-custom` | `String` | `GroovyScriptRequest` | `ActionCustomScript` |
| `flow.action-reject` | `String` | `GroovyScriptRequest` | `ActionRejectScript` |

所有脚本的 `method` 均为 `"run"`，`binds` 均为 `{ "$bind": GroovyScriptBind.class }`。引入 `flow-engine-starter-infra-script` 时由 `ScriptMetadataProvider` 启动注册；无 Spring 容器时由集成方显式注册元数据。

### 脚本在引擎中的使用位置

| 脚本 | 用途 | 使用位置 |
|---|---|---|
| `RouterNodeScript` | 路由节点选择下一节点（返回目标 nodeId） | `RouterStrategy` |
| `NodeTitleScript` | 生成节点标题（待办标题） | `NodeTitleStrategy`（`NodeStrategyManager.generateTitle`） |
| `ConditionScript` | 条件分支判断（返回 true/false） | `ConditionBranchNode`、`InclusiveBranchNode` |
| `TriggerScript` | 触发节点执行副作用（忽略返回值） | `TriggerStrategy` |
| `SubProcessScript` | 生成子流程发起请求（返回 `FlowCreateRequest` 或集合） | `SubProcessStrategy` |
| `SubProcessResultScript` | 判定子流程是否全部结束 | `SubProcessStrategy` |
| `OperatorLoadScript` | 加载节点操作人（返回 `List<Long>` / `List<OperatorKey>` / `List<IFlowOperator>`，可混用） | `OperatorLoadStrategy` |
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

## 4. 脚本引用与生命周期

### 4.1 业务对象：`FlowScriptRef`

- 12 个包装类、17 个槽位的脚本字段均为 `FlowScriptRef`，并用 `@GroovyScript(type = ..., mode = ScriptMode.REF)` 标注；只写 `type` 不写 `mode` 会按默认 KEY 解析并在扫描时失败。
- `FlowScriptRef.of(content)` 表示尚未保存的新脚本；`FlowScriptRef.of(key, content)` 表示已保存脚本。正文不可变（`change` 返回新实例），key 只允许 `null → 值` 回填（`bindKey`）。
- 已有 key 但正文为空时，保存前由 `FlowScriptRefs.save` 从运行时快照/脚本表补齐；补不到直接失败，禁止把空正文写回脚本行。
- 同一个 `FlowScriptRef` 实例不允许跨槽位共享：保存 Gateway 按对象身份去重且不报错，共享会导致一次 key 回填串掉多个槽位；`FlowScriptRefs` 会显式拒绝。

### 4.2 JSON 边界：key 与 ref 两种视图

`FlowScriptJsonContext` 是唯一换算入口：

| 视图 | 用途 | 脚本字段形态 |
|---|---|---|
| `KEY` | `t_flow_workflow` / `t_flow_workflow_version` / `t_flow_workflow_runtime.workflow`、导入导出 | key；纯内存序列化遇到未保存脚本时回退正文 |
| `REF` | 设计器加载 / 新建流程 / 新建节点 / 新建自定义动作 | `{key, content}`；新脚本 key 可为空 |

- `Workflow.toJson()` 是持久化视图；`Workflow.toDesignJson()` 是设计器视图。
- `Workflow.formJson(json)` 用于本机解析；`Workflow.formJson(json, contents)` 用于导入/运行时快照，`contents` 是 key → content。
- `fromJson` 接受字符串 key、历史内联正文或 `{key, content}`；key 缺正文时 fail-fast（异常包含 key 和槽位）。`fromLegacyString` 用于 `setScript(String)` 兼容入口，裸 key 不在 set 时回查正文，留到保存/执行阶段处理。
- `FlowScriptRef` 没有 `getKey`/`getContent`，fastjson 直接序列化会得到 `{"new":false}`；设计器 JSON 必须用 `{key, content}` 显式 Map/DTO。

### 4.3 保存 / 版本复制 / 删除

保存路径（`WorkflowService.saveWorkflowVersion`）：

1. 解析设计 JSON → 业务对象（脚本引用带正文或 key）。
2. `FlowScriptRefs.save(workflow)`：补齐已有 key 的正文 → `FlowScriptRepositoryGateway.saveAll(records)` 批量 upsert → 新脚本生成 key 并回填。
3. `toMap()` / `toJson()` 只写 key，落 `t_flow_workflow` / `t_flow_workflow_version`。
4. `FlowScriptRefs.assertAllPersisted(workflow)` 兜底：持久化视图不允许再出现无 key 的脚本。
5. 以上步骤与流程/版本落库在同一事务内（`WorkflowService` 保存入口带 `@Transactional`）。

版本与删除：

- 新版本：`FlowScriptRefs.copyForNewVersion` 把已有 key 的槽位换成「同正文、无 key」的新引用，再由 `save` 生成新 key；旧版本继续引用旧 key，互不影响。
- 删除流程/版本：`FlowScriptRefs.delete` → `FlowScriptRepositoryGateway.deleteByKeys`，重复删除幂等。
- 孤儿清理暂不启用：当前与历史版本保留各自 key，不做 `sync(previous)` 级联删除；避免误删历史版本仍在引用的脚本。

> `FlowScriptRefScanner` 直接扫描流程对象图并产出扁平化的 `FlowScriptRecord`，保存时交给 `FlowScriptRepositoryGateway.saveAll`；不依赖上游扫描器的对象图深度限制。

### 4.4 运行时快照

- `WorkflowRuntime` 构造时由 `FlowScriptRefs.snapshot(workflow)` 从业务对象收集 `key → content`，存入 `WorkflowRuntime.scripts`。
- `WorkflowRuntime.toWorkflow()` 调用 `Workflow.formJson(workflow, scripts)`，用快照正文还原脚本引用，不依赖线程缓存装载顺序。
- `FlowScriptRuntimeContext.invoke(metaType, ref, binds, args)`：优先 `FlowRuntimeScriptLocalCache` 快照正文，其次 ref 正文，最后脚本表；编译缓存按正文 SHA256 键控，所以设计期修改脚本不会影响在途流程。

### 4.5 脚本存储与装配

| 事项 | 说明 |
|---|---|
| 表 | `t_script_key`（`id` / `meta_type` / `content` / `update_time` / `status`） |
| 仓储 | `flow-engine-starter-infra-script` 依赖 `springboot-script-starter`，提供 `ScriptKeyRefRepository` 的 JDBC 实现并注册到 `ScriptKeyRefContext`；example 不再自建脚本仓储 |
| 元数据 | `flow-engine-starter-infra-script` 把 `FlowScriptTypes.metadata()` 映射并注册到脚本库 |
| key 规则 | `flow-engine-starter-infra-script` 注册 18 字符 key 生成器（默认生成器是 32 位 UUID） |
| REST | `springboot-script-starter` 提供 `/api/script`；兼容层 `/api/groovy-script/*` 默认开启，其中 `/save` 只覆盖已存在脚本 |
| 程序化接入 | 未引入 infra-script 时必须实现并注册 `FlowScriptExecutorGateway` / `FlowScriptRepositoryGateway`；framework 启动/调用 fail-fast |
| 升级 | 见 [0.4.0-script-ref.sql](./sql/0.4.0-script-ref.sql)；旧 `t_groovy_script*` 保留只读，临时脚本迁为 `READY` |

### 4.6 前端契约

- 设计器 API 通过 `scriptView=KEY|REF` 选择脚本形态，**默认 KEY**：旧前端继续按 key 读取/保存；0.4 新前端显式传 `REF`，加载/新建返回 `{key, content}`，保存返回回填 key 后的设计器 JSON。
- KEY 视图下，`create` / `create-node` / `create-custom-action` 会先把无 key 的默认脚本物化为 DRAFT，保证旧前端能按 key 读取/编辑；REF 视图不做物化。
- 编辑器只更新前端状态，不再按 key 即时保存；脚本正文随流程定义一起提交，避免「编辑器已保存新正文 → 定义里是旧正文 → 保存定义覆盖」。
- 新节点/默认脚本在 REF 视图下保存前 key 为空，编辑器必须支持空 key（不按 key GET、不按 key 保存）。
- 旧前端仍可发送 key：后端按 key 从脚本表加载正文，功能兼容；但每次保存会轮换 key，旧 key 不再被新定义引用。

## 5. 替换默认脚本

### 5.1 全局替换（`IScriptRegistry`）

实现 `IScriptRegistry` 并注册到 `ScriptRegistryContext`，即可替换全部默认脚本。**返回值是脚本正文，不是 key**：REF 模式下新脚本在保存流程定义时才落库生成 key。

```java
public class CustomScriptRegistry implements IScriptRegistry {
    @Override public String getRouterScript() { return "def run(request){ return request.getStartNode().getId() }"; }
    @Override public String getNodeTitleScript() { return "def run(request){ return '自定义标题' }"; }
    // ... 12 个方法全部实现（返回 null 表示无默认脚本）
}

ScriptRegistryContext.getInstance().setRegistry(new CustomScriptRegistry());
```

默认实现 `DefaultScriptRegistry` 直接返回 `ScriptDefaultConstants` 的正文常量，不再创建临时脚本。

### 5.2 单流程配置

每个节点策略/动作中的脚本字段都是 REF 槽位（如 `OperatorLoadStrategy.operatorLoadScript`）。设计器返回 `{key, content}`，编程式构建可直接传 `FlowScriptRef.of(content)`；保存流程定义时统一写入 `t_script_key`。

## 6. 脚本执行引擎

- 执行入口：framework 的 `FlowScriptExecutorGateway`；生产实现 `flow-engine-starter-infra-script` 委托 `ScriptExecutor`，方法名/返回类型/出入参来自 infra-script 注册的 `FlowScriptTypes` 元数据。
- 编译缓存：按脚本正文 SHA256 键控的 LRU 缓存，默认上限 10240。
- 草稿：`FlowScriptRepositoryGateway.saveDraft` 由 infra-script 委托脚本库实现；流程侧默认不使用（新脚本在流程保存时直接 READY），仅 `scriptView=KEY` 兼容旧前端时为新建节点默认脚本物化 DRAFT。
- REST：`/api/script`（新）与 `/api/groovy-script/*`（兼容）。

## 7. 脚本辅助工具

`GroovyScriptUtils`（`flow-engine-framework/.../script/utils/GroovyScriptUtils.java`）：

```java
clearComments(String script)     // 去除 // 单行注释后 trim
getReturnScript(String script)   // 提取 def run(...) 中的 return 表达式（供 ActionCustomScript.getTriggerType 静态解析触发类型）
```

`ActionCustomScript.getTriggerType()` 不执行脚本，直接读取 `script.content()` 并静态解析 return 字面量得到动作触发类型。
