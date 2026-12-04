---
name: flow-engine-framework/script
module: flow-engine-framework
description: 脚本引用与执行编排，含注册表、脚本类型封装、执行上下文与三个脚本 Gateway 端口
status: 已实现
scope: 后端
source: 项目自有
import: "com.codingapi.flow:flow-engine-framework"
symbols:
  - IScriptRegistry
  - DefaultScriptRegistry
  - ScriptRegistryContext
  - IScriptExecutor
  - IScriptResolver
  - IScriptEditor
  - FlowScriptGatewayContext
  - FlowScriptRef
  - ScriptRefScanner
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
  - TriggerScript
  - GroovyScriptBind
  - GroovyScriptRequest
  - GroovyWorkflowRequest
  - FlowScriptContext
  - IBeanFactory
content_hash: 42b4c00cdcb8aac4c1695f7d503b1ec953ab4ea3b3f92067e2312c31ea9d4a69
---

## 解决什么问题

提供流程引擎的 Groovy 脚本运行时能力，解决以下问题：

- **脚本注册表**：通过 `ScriptRegistryContext` 单例管理各类默认脚本，支持替换默认实现
- **脚本类型封装**：将各种脚本场景封装为强类型类（如 `RouterNodeScript`、`ConditionScript` 等）
- **脚本执行上下文**：`FlowScriptContext` 提供脚本 `$bind` 上下文（Spring Bean、流程记录、操作者查询），内部持有 `IBeanFactory` 并委托其实现；脚本的实际执行由 `FlowScriptRuntimeContext` 结合 spring-boot 的 `GroovyScript` 完成
- **脚本请求封装**：`GroovyScriptRequest` / `GroovyWorkflowRequest` 封装脚本执行所需的参数

## 如何使用

### 脚本注册表

`ScriptRegistryContext.getInstance()` 提供获取各类默认脚本的能力：

| 方法 | 脚本类型 |
|------|---------|
| `getRouterScript()` | 路由脚本 — 决定下一节点走向 |
| `getConditionScript()` | 条件脚本 — 条件分支判断 |
| `getNodeTitleScript()` | 节点标题脚本 — 动态生成节点标题 |
| `getTriggerScript()` | 触发器脚本 — 自动触发条件 |
| `getSubProcessScript()` | 子流程脚本 — 子流程触发规则 |
| `getOperatorLoadScript()` | 操作者加载脚本 — 加载节点操作者 |
| `getOperatorMatchScript()` | 操作者匹配脚本 — 匹配操作者 |
| `getErrorTriggerScript()` | 错误触发脚本 — 异常处理规则 |
| `getActionCustomScript()` | 自定义动作脚本 — 自定义动作行为 |
| `getActionDisplayScript()` | 动作展示脚本 — 控制动作按钮是否展示 |
| `getActionRejectScript()` | 拒绝动作脚本 — 拒绝动作行为 |
| `getSubProcessResultScript()` | 子流程结果确认脚本 — 判断子流程结果（默认委托 `getConditionScript`） |

### 自定义脚本注册

```java
// 替换默认脚本注册实现
ScriptRegistryContext.getInstance().setRegistry(new IScriptRegistry() {
    @Override
    public String getRouterScript() {
        return "return customRouterLogic;";
    }
    // ... 其他方法
});
```

### 异常触发脚本（errorTrigger）返回格式

节点取人为空时执行，按返回值分流为三种处理方式（前两种为历史能力，`prompt` 为 issue #296 新增）：

| 返回值 | 处理方式 | 说明 |
|---|---|---|
| `[type:'prompt', message:'...']` | 异常提示 | 阻断本次操作并展示文案，事务回滚；默认脚本即此形式 |
| `[type:'node', node:'节点id']` | 指定节点 | 跳转到指定节点继续办理 |
| `[type:'operators', operators:[1,2]]` | 指定人员 | 使用给定人员兜底，继续生成记录 |
| `'节点id'` / `[1,2]` / `1` | 兼容写法 | 依次等价于 `node` / `operators` / 单个人员，历史脚本无需改动 |

Map 未声明 `type` 时按 `message` → `node` → `operators` 的顺序推断。`@SCRIPT_META` 应与返回类型一致（如 `{"type":"prompt"}`），设计器据此渲染配置面板；`getErrorTriggerScript()` 的默认实现返回「异常提示」，业务方可通过 `ScriptRegistryContext#setRegistry` 整体覆盖文案或改为其他处理方式。

### 脚本执行上下文

`FlowScriptContext` 承载脚本的 `$bind` 上下文，内部持有 `IBeanFactory` 字段并委托其实现（具体实现由 starter 的 `FlowScriptContextRegister` 装配），供 Groovy 脚本以 `$bind.getBean(...)`、`$bind.getRecordById(...)`、`$bind.getOperatorById(...)` 等方式访问 Spring 容器中的 Bean、流程记录与操作者信息；脚本的实际执行由 `FlowScriptRuntimeContext` 结合 spring-boot 的 `GroovyScript` 完成。

## 使用实例

```java
// 获取默认路由脚本
String routerScript = ScriptRegistryContext.getInstance().getRouterScript();

// 创建路由脚本实例并结合 FlowSession 执行
RouterNodeScript script = new RouterNodeScript(routerScript);
Object result = script.execute(flowSession);

// 替换默认脚本注册
ScriptRegistryContext.getInstance().setRegistry(customRegistry);
```

## 脚本 Gateway 端口（issue #316）

`script` 字段是**不透明的脚本引用**（裸 `String`），framework 不解析、不生成、不改写。三个端口位于 `com.codingapi.flow.gateway`：

| 端口 | 职责 | 实现位置 |
|---|---|---|
| `IScriptExecutor` | 按引用执行、按快照正文执行、读取正文 | `infra-groovy` 的 `KeyModeScriptGatewayProvider` / `InlineScriptGatewayProvider` |
| `IScriptResolver` | 引用解析为正文、运行时快照、导出正文 | 同上 |
| `IScriptEditor` | 保存、版本隔离、删除、归一化、导入重建 | 同上 |

`FlowScriptGatewayContext` 是唯一装配入口（显式注册优先，否则 `ServiceLoader` 发现 `IScriptGatewayProvider`）。`@FlowScriptRef` 与 `ScriptRefScanner` 是 framework 自有的引用标记与扫描器；`DefaultScriptRegistry` 直接返回脚本文本常量，由实现决定是否需要生成 key。

key 模式（默认）保持既有数据与 REST 不变；`flow.script.ref-mode=inline` 时正文即引用，不落脚本库、快照为空、生命周期空操作。前端通过 `configureScriptReference({ mode })` 注入相同模式。
