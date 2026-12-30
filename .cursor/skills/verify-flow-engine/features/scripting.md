# 脚本引用、执行和兼容性

> 模块 flow-engine-framework / infra-script · 范围为脚本引用、执行和兼容性 · 前置见[运行说明](../SKILL.md)。

规则维护者修改脚本，运行中流程依照自己的定义和上下文执行，持久化的引用能恢复脚本内容。

## Sub-features

- `references` 脚本键与内容转换。
- `runtime` 规则执行、异常与注册。
- `custom` 自定义动作和静态目标。
- `gateway` 执行与存储网关。

## How to get to it (user POV)

从节点的脚本编辑器进入编译验证，或从 [脚本接口](../../../../.claude/skills/verify-flow-engine-api/features/scripts.md) 进入元数据、草稿、保存、执行和发布。

## Driving it with verify-libraries

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-scripting --scope java
```

在仓库根目录执行。命令运行该层所有用例，在 `artifacts/verify-libraries/lib-scripting/suites.json` 中按 `feature=scripting` 读取源文件与逐条结果。重复执行请更换编号。

| 场景 | 代表性测试类或包 | 预期结果 |
|---|---|---|
| 脚本键与内容转换 | `FlowScriptRefTest`、`FlowScriptRefsTest`、`FlowScriptJsonContextTest`、`FlowScriptMetadataTest` | 检查引用序列化、元数据、缺失键和旧格式。 |
| 规则执行、异常与注册 | `FlowScriptRuntimeContextTest`、`ScriptRegistryCompatibilityTest`、`ErrorTriggerScriptTest` | 核对执行返回值、默认注册及异常分支，检查不同场景的上下文。 |
| 自定义动作和静态目标 | `ActionCustomScriptCompatibilityTest`、`ActionCustomScriptStaticTriggerTypeTest` | 只有可确定的脚本目标能用于静态预检，动态脚本保留无法确定的结果。 |
| 执行与存储网关 | `FlowScriptExecutorGatewayImplTest`、`FlowScriptRepositoryGatewayImplTest`、`FlowScriptInfraAutoConfigurationTest` | 检查接入组件、按键回读与调用结果。 |

## Gotchas

脚本运行时使用仓库内置的本地测试数据。节点视图脚本的同实例回读只证明本次实例的可见结果。
