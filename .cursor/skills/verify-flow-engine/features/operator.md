# 操作人、选人和多身份

> 模块 flow-engine-framework · 范围为操作人、选人和多身份 · 前置见[运行说明](../SKILL.md)。

用户使用不同身份发起或办理同一业务，审批留痕和访问范围由各自的规则决定。

## Sub-features

- `selection` 脚本选人、发起人或审批人指定、人数与受托人。
- `identity` 按用户匹配与严格身份匹配。
- `persistence` 缓存键、身份落库、查询和合并。

## How to get to it (user POV)

在示例应用右下角切换操作身份，或通过 [多身份接入](../../../../docs/Integration/operator-identity.md) 指定身份和匹配策略。开发者使用 `OperatorKey` 传递参与人。

## Driving it with verify-libraries

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-operator --scope java
```

在仓库根目录执行。命令运行该层所有用例，在 `artifacts/verify-libraries/lib-operator/suites.json` 中按 `feature=operator` 读取源文件与逐条结果。重复执行请更换编号。

| 场景 | 代表性测试类或包 | 预期结果 |
|---|---|---|
| 脚本选人、发起人或审批人指定、人数与受托人 | `OperatorSelectTest`、`OperatorMaxCountTest`、`FlowForwardOperatorTest`、`OperatorScriptResultResolverTest` | 核对合法候选人、超限拒绝、脚本返回值与委托结果。 |
| 按用户匹配与严格身份匹配 | `OperatorKeyTest`、`OperatorIdentityPermissionTest`、`OperatorIdentityUserOnlyPermissionTest`、`OperatorIdentityHeaderTest` | 不同身份按匹配策略决定是否可办理，身份头优先顺序和默认身份符合契约。 |
| 缓存键、身份落库、查询和合并 | `FlowOperatorLocalThreadCacheTest`、`FlowRecordIdentityConvertorTest`、`FlowTodoIdentityQueryTest`、`FlowIssue354AddAuditOperatorTest` | 加签记录保留被加签人的账号、姓名、身份。查询与处理留痕可区分归属人和实际办理人。 |

## Gotchas

浏览器默认按人员展示跨身份待办。严格模式单测与演示配置的结论分开阅读，见[操作身份](../../../../.claude/skills/verify-flow-engine/features/identity-switch.md)。
