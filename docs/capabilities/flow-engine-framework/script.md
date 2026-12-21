---
name: flow-engine-framework/script
module: flow-engine-framework
description: Groovy 脚本 REF 模型：业务对象持 FlowScriptRef，持久化只写 key，执行/存储经 Gateway 下沉到 infra-script
status: 已实现
scope: 后端
source: 项目自有
import: "com.codingapi.flow:flow-engine-framework"
symbols:
  - FlowScriptRef
  - FlowScriptMetadata
  - FlowScriptTypes
  - FlowScriptJsonContext
  - FlowScriptRefs
  - FlowScriptRefScanner
  - FlowScriptRecord
  - FlowScriptExecutorGateway
  - FlowScriptRepositoryGateway
  - FlowScriptGatewayContext
  - FlowScriptRuntimeContext
  - IScriptRegistry
  - DefaultScriptRegistry
  - ScriptRegistryContext
  - ScriptDefaultConstants
  - ActionCustomScript
  - ActionRejectScript
  - ConditionScript
  - ErrorTriggerScript
  - NodeTitleScript
  - OperatorLoadScript
  - OperatorMatchScript
  - RouterNodeScript
  - SubProcessScript
  - SubProcessResultScript
  - TriggerScript
  - ActionDisplayScript
  - GroovyScriptBind
  - GroovyScriptRequest
  - GroovyWorkflowRequest
  - FlowScriptContext
  - IBeanFactory
content_hash: 42b4c00cdcb8aac4c1695f7d503b1ec953ab4ea3b3f92067e2312c31ea9d4a69
---

## 解决什么问题

提供流程引擎的 Groovy 脚本运行时能力：

- **统一的脚本引用**：业务对象上的脚本字段是 `FlowScriptRef`（key + content），流程定义落库只写 key，脚本正文存 `t_script_key`。
- **依赖隔离**：framework 只依赖脚本 annotation（`@GroovyScript`/`ScriptMode`）与自有值对象/元数据；执行与存储通过 Gateway 隔离，实现在 `flow-engine-starter-infra-script`。
- **类型元数据上移**：12 类脚本的方法名、返回类型、绑定与请求对象由 `FlowScriptTypes` 以 `FlowScriptMetadata` 定义，执行器按 `metaType` 取元数据。
- **两种序列化视图**：`FlowScriptJsonContext` 统一换算持久化视图（key）与设计器/传输视图（`{key, content}`）。
- **生命周期**：`FlowScriptRefs` 负责批量保存、key-only 正文保护、共享引用拒绝、新版本换 key、删除与运行时快照；保存时无 key 新建、有 key 更新，不产生 DRAFT。
- **快照隔离**：运行时优先使用 `WorkflowRuntime.scripts` 的快照正文，设计期修改脚本不影响在途流程。

## 核心模型

| 对象 | 职责 | 代码路径 |
|---|---|---|
| `FlowScriptRef` | 脚本引用（content + key）；正文不可变，key `null → 值` 回填 | `flow-engine-framework/.../script/ref/FlowScriptRef.java` |
| `FlowScriptMetadata` | 脚本执行元数据（type/method/returnType/binds/requests） | `flow-engine-framework/.../script/ref/FlowScriptMetadata.java` |
| `FlowScriptTypes` | 12 类脚本的 `metaType` 与元数据 | `flow-engine-framework/.../script/ref/FlowScriptTypes.java` |
| `FlowScriptJsonContext` | key/ref 换算；`fromJson` 失败语义；内联正文判定 | `flow-engine-framework/.../script/ref/FlowScriptJsonContext.java` |
| `FlowScriptRefs` | 保存、版本复制、删除、快照、持久化断言 | `flow-engine-framework/.../script/ref/FlowScriptRefs.java` |
| `FlowScriptRefScanner` | 对象图槽位扫描（含 owner，不依赖脚本库扫描器） | `flow-engine-framework/.../script/ref/FlowScriptRefScanner.java` |
| `FlowScriptExecutorGateway` | 执行端口 | `flow-engine-framework/.../gateway/FlowScriptExecutorGateway.java` |
| `FlowScriptRepositoryGateway` | 存储端口（load/save/saveAll/delete/metaTypeOf） | `flow-engine-framework/.../gateway/FlowScriptRepositoryGateway.java` |
| `FlowScriptGatewayContext` | Gateway 注册上下文（`com.codingapi.flow.context`），未注册 fail-fast | `flow-engine-framework/.../context/FlowScriptGatewayContext.java` |
| `FlowScriptRuntimeContext` | 运行时执行代理（快照优先） | `flow-engine-framework/.../script/runtime/FlowScriptRuntimeContext.java` |
| `IScriptRegistry` / `DefaultScriptRegistry` | 默认脚本正文（不是 key） | `flow-engine-framework/.../script/registry/` |

### 类型与槽位

- 12 个包装类：`RouterNodeScript`、`NodeTitleScript`、`ConditionScript`、`TriggerScript`、`SubProcessScript`、`SubProcessResultScript`、`OperatorLoadScript`、`OperatorMatchScript`、`ErrorTriggerScript`、`ActionDisplayScript`、`ActionCustomScript`、`ActionRejectScript`。
- 字段统一标注 `@GroovyScript(type = FlowScriptTypes.X, mode = ScriptMode.REF)`；只写 `type` 不写 `mode` 会在扫描时失败。
- 17 个模型槽位分布在节点、策略、动作与 `Workflow.operatorCreateScript` 上。

## 如何使用

### 默认脚本

```java
String content = ScriptRegistryContext.getInstance().getRouterScript();
RouterNodeScript script = new RouterNodeScript(FlowScriptRef.of(content));
```

`IScriptRegistry` 返回**脚本正文**；兼容返回值是裸 key 的既有实现：按 key-only ref 处理，保存/执行时从脚本表补齐正文。

### 保存流程定义

```java
FlowScriptRefs.save(workflow);          // 新脚本生成 key，已有 key 的 ref 补齐正文
FlowScriptRefs.assertAllPersisted(workflow);
workflowRepository.save(workflow);     // toJson 只写 key
```

保存与流程/版本落库必须处于同一事务；新版本先 `FlowScriptRefs.copyForNewVersion(version)` 再保存，旧版本继续引用旧 key。

### 解析流程定义

```java
Workflow workflow = Workflow.formJson(json);                    // 本机：key → 脚本表
Workflow workflow = Workflow.formJson(json, groovyScripts);     // 导入/运行时：文件/快照内容
String designJson = workflow.toDesignJson();                    // 设计器：{key, content}
```

`fromJson` 接受字符串 key、内联正文或 `{key, content}`；key 缺正文时 fail-fast。`FlowScriptRef` 没有 getter，**禁止直接交给 fastjson**（会得到 `{"new":false}`）。

### 执行

```java
String title = FlowScriptRuntimeContext.getInstance()
        .invoke(FlowScriptTypes.NODE_TITLE, scriptRef, Map.of("$bind", bind), request);
```

执行优先级：`FlowRuntimeScriptLocalCache` 快照 → ref 正文 → 存储 Gateway；编译缓存按正文 SHA256 键控。

### 自定义动作静态解析

`ActionCustomScript.resolveStaticTriggerType()` 不执行脚本，仅当脚本存在唯一 `return` 且返回单个字符串字面量时返回该动作类型；动态表达式、多个 `return`、控制流或空脚本返回 `null`（无法静态判定）。只读预检使用该结果判断自定义动作是否委派给 `PassAction`，无法判定时返回 `confirmationUndetermined: true`。

## 约束

1. **REF-only**：流程脚本字段必须是 `FlowScriptRef` 且 `mode=REF`；保存时通过 `FlowScriptRecord` 扁平化交给 Gateway，不依赖上游扫描器的对象图深度。
2. **已有 key ⇒ 正文非空**：`FlowScriptRefs.save` 从运行时快照/存储 Gateway 补齐正文，补不到直接失败；infra-script 的存储实现禁止把空正文写回脚本行。
3. **禁止共享 ref 实例**：同一 `FlowScriptRef` 跨槽位共享会导致一次 key 回填串掉多个槽位；`FlowScriptRefs` 显式拒绝。
4. **两种视图不可混用**：持久化只写 key；设计器/传输写 `{key, content}`。`FlowScriptJsonContext` 是唯一换算入口。
5. **运行时快照优先**：`WorkflowRuntime.toWorkflow()` 必须显式传入 `scripts` 快照，不能依赖线程缓存装载顺序。
6. **Gateway fail-fast**：未引入 `flow-engine-starter-infra-script` 且未注册 Gateway 时，保存/执行直接给出明确错误，不使用空实现。
7. **保存即创建/更新**：`create` 系列接口不写脚本行；`FlowScriptRefs.save` 对无 key 的 ref 创建、有 key 的 ref 更新；流程侧不产生 DRAFT。
8. **清理按引用判定**：普通保存只清理本流程保存后不再引用、且未被其他流程/版本引用的 key；创建新版本轮换 key 时保留旧 key（历史版本仍引用）；删除流程先删定义，再清理仅本流程独占的 key；REPLACE 导入不物理删除旧脚本行。

## 相关测试

- `FlowScriptJsonContextTest`：两种视图、fastjson 兼容、key 缺正文 fail-fast。
- `FlowScriptRefsTest`：批量保存、正文保护、共享引用、版本复制换 key。
- `ScriptRegistryCompatibilityTest`：自定义 registry 返回裸 key 的兼容。
- `WorkflowScriptRefServiceTest`：流程定义持久化只写 key、保存轮换 key、运行时快照隔离、条件分支深层脚本扫描。
- `WorkflowTransferServiceTest`：导入导出兼容 key + `groovyScripts`。
