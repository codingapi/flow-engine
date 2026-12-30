# Spring 接入、事件与数据边界

> 模块 starter / infra-db / example · 范围为 Spring 接入、事件与数据边界 · 前置见[运行说明](../SKILL.md)。

接入方提供仓储、选择配置、订阅事件，并用示例应用核对真实流程和模拟记录的分隔。

## Sub-features

- `events` 事务与事件投递。
- `configuration` 配置与错误处理。
- `storage` 持久化转换与模拟实例。

## How to get to it (user POV)

按 [集成文档](../../../../docs/Integration/README.md) 引入 starter 并启动示例应用。通过 Spring 事件监听接收通知，通过模拟入口单独演练流程。

## Driving it with verify-libraries

```bash
.cursor/skills/verify-flow-engine/scripts/verify-libraries --run-id lib-integration --scope java
```

在仓库根目录执行。命令运行该层所有用例，在 `artifacts/verify-libraries/lib-integration/suites.json` 中按 `feature=integration` 读取源文件与逐条结果。重复执行请更换编号。

| 场景 | 代表性测试类或包 | 预期结果 |
|---|---|---|
| 事务与事件投递 | `FlowEventPublisherTest`、`SpringFlowEventPublisherIntegrationTest`、`FlowDoneEventCountTest`、`FlowRecordSaveEventTest` | 核对事务提交与回滚的差异、同一流程事件顺序、保存及已办事件条数。 |
| 配置与错误处理 | `FlowPropertiesTest`、`FlowExceptionHandlerResolverTest` | 配置解析与异常响应符合接入预期。 |
| 持久化转换与模拟实例 | `FlowRecordContentConvertorTest`、`FlowReissueRecordConvertorTest`、`MockInstanceFactoryTest`、`MockFlowCreateReproduceTest` | 核对二次发起转换、记录内容、沙箱隔离和过期处理。 |

## Gotchas

本地演示使用 H2，未连接生产数据库、外部消息系统或真实用户。Spring 事件核验不代表外部通知已经送达。
