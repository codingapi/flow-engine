---
name: flow-engine-framework/script
module: flow-engine-framework
description: Groovy 脚本 REF 模型：业务对象持 ScriptKeyRef，持久化只写 key，运行时按快照执行
status: 已实现
scope: 后端
source: 项目自有
import: "com.codingapi.flow:flow-engine-framework"
symbols:
  - ScriptKeyRef
  - FlowScriptTypes
  - FlowScriptJsonContext
  - FlowScriptRefs
  - FlowScriptRefScanner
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

- **统一的脚本引用**：业务对象上的脚本字段是 `ScriptKeyRef`（key + content），流程定义落库只写 key，脚本正文存 `t_script_key`。
- **类型元数据上移**：12 类脚本的方法名、返回类型、绑定与请求对象由 `FlowScriptTypes` 定义，执行器按 `metaType` 取元数据，不再把元数据寄生在脚本行里。
- **两种序列化视图**：`FlowScriptJsonContext` 统一换算持久化视图（key）与设计器/传输视图（`{key, content}`）。
- **生命周期**：`FlowScriptRefs` 负责批量保存、key-only 正文保护、共享引用拒绝、新版本换 key、删除与运行时快照。
- **快照隔离**：运行时优先使用 `WorkflowRuntime.scripts` 的快照正文，设计期修改脚本不影响在途流程。

## 核心模型

| 对象 | 职责 | 代码路径 |
|---|---|---|
| `ScriptKeyRef` | 脚本引用（content + key）；正文不可变，key `null → 值` 回填 | `flow-engine-framework/.../script/ref/FlowScriptTypes.java` 的依赖类型 |
| `FlowScriptTypes` | 12 类脚本的 `metaType` 与 `ScriptMetadata` | `flow-engine-framework/.../script/ref/FlowScriptTypes.java` |
| `FlowScriptJsonContext` | key/ref 换算；`fromJson` 失败语义；内联正文判定 | `flow-engine-framework/.../script/ref/FlowScriptJsonContext.java` |
| `FlowScriptRefs` | 保存、版本复制、删除、快照、持久化断言 | `flow-engine-framework/.../script/ref/FlowScriptRefs.java` |
| `FlowScriptRefScanner` | 对象图槽位扫描（含 owner、深度 32） | `flow-engine-framework/.../script/ref/FlowScriptRefScanner.java` |
| `FlowScriptRuntimeContext` | 运行时执行代理（快照优先） | `flow-engine-framework/.../script/runtime/FlowScriptRuntimeContext.java` |
| `IScriptRegistry` / `DefaultScriptRegistry` | 默认脚本正文（不是 key） | `flow-engine-framework/.../script/registry/` |

### 类型与槽位

- 12 个包装类：`RouterNodeScript`、`NodeTitleScript`、`ConditionScript`、`TriggerScript`、`SubProcessScript`、`SubProcessResultScript`、`OperatorLoadScript`、`OperatorMatchScript`、`ErrorTriggerScript`、`ActionDisplayScript`、`ActionCustomScript`、`ActionRejectScript`。
- 字段统一标注 `@GroovyScript(type = FlowScriptTypes.X, mode = ScriptMode.REF)`；只写 `type` 不写 `mode` 会按默认 KEY 解析并在扫描时失败。
- 17 个模型槽位分布在节点、策略、动作与 `Workflow.operatorCreateScript` 上，全部迁移完成后才能使用 `GroovyScriptBatchStore`（它只接受 REF 字段）。

## 如何使用

### 默认脚本

```java
String content = ScriptRegistryContext.getInstance().getRouterScript();
RouterNodeScript script = new RouterNodeScript(ScriptKeyRef.of(content));
```

`IScriptRegistry` 的返回值是**脚本正文**；实现方返回 key 会被当成正文执行。默认实现直接返回 `ScriptDefaultConstants` 的正文常量。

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

`fromJson` 接受字符串 key、历史内联正文或 `{key, content}`；key 缺正文时 fail-fast。`ScriptKeyRef` 没有 getter，**禁止直接交给 fastjson**（会得到 `{"new":false}`）。

### 执行

```java
String title = FlowScriptRuntimeContext.getInstance()
        .invoke(FlowScriptTypes.NODE_TITLE, scriptRef, Map.of("$bind", bind), request);
```

执行优先级：`FlowRuntimeScriptLocalCache` 快照 → ref 正文 → 脚本表；编译缓存按正文 SHA256 键控。

## 约束

1. **REF-only**：`GroovyScriptBatchStore` 对 KEY/CONTENT 字段（即使值为 null）fail-fast；迁移必须一次性完成 17 个槽位。
2. **已有 key ⇒ 正文非空**：`GroovyScriptBatchStore.save()` 对 `content == null` 的 ref 会按空串整行覆盖；`FlowScriptRefs.save` 先补齐正文，补不到直接失败。
3. **禁止共享 ref 实例**：BatchStore 按对象身份去重且不报错；`FlowScriptRefs` 检测到同一实例跨槽位时抛 `FlowStateException`。
4. **两种视图不可混用**：持久化只写 key；设计器/传输写 `{key, content}`。`FlowScriptJsonContext` 是唯一换算入口。
5. **运行时快照优先**：`WorkflowRuntime.toWorkflow()` 必须显式传入 `scripts` 快照，不能依赖线程缓存装载顺序。

## 相关测试

- `FlowScriptJsonContextTest`：两种视图、fastjson 兼容、key 缺正文 fail-fast。
- `FlowScriptRefsTest`：批量保存、正文保护、共享引用、版本复制换 key。
- `WorkflowScriptRefServiceTest`：流程定义持久化只写 key、保存轮换 key、运行时快照隔离、条件分支深层脚本扫描。
- `WorkflowTransferServiceTest`：导入导出兼容 key + `groovyScripts`。
