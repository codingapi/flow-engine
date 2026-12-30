# 脚本编译、草稿、发布与节点视图

> 模块为示例应用 REST 接口，范围为脚本编译、草稿、发布与节点视图。前置见[验证说明](../SKILL.md)。

脚本编辑者校验语法、试运行、维护脚本内容，并验证兼容入口。

## Sub-features

- `script-schema` 元数据目录、指定类型、参数结构。
- `script-run` 正误语法、参数变化对试运行结果的影响。
- `script-publish` 草稿读取、发布、重复发布、独立脚本新建与覆盖。
- `script-legacy` 新旧入口交叉写入、读取并核对元数据。
- `script-view` 节点视图脚本按键写入和替换缓存。

## How to get to it (user POV)

- 元数据使用 `GET /api/script/metadata`、`GET /api/script/metadata/{type}`、`GET /api/script/metadata/{type}/schema`。
- 内容操作使用 `POST /api/script/compile`、`POST /api/script/execute`、`POST /api/script`、`POST /api/script/draft`、`POST /api/script/{key}/publish` 和 `GET /api/script/{key}`。
- 兼容入口提供 `POST /api/groovy-script/compile`、`POST /api/groovy-script/save`、`GET /api/groovy-script/getScript`、`GET /api/groovy-script/getMetadata`。
- 节点视图使用 `POST /api/cmd/node-view/save` 和 `GET /api/cmd/node-view/getScript`。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-scripts --feature scripts --port 19452
```

1. 选 `flow.action-display` 并查看 `run` 方法及请求结构。编译合法脚本和缺少结束括号的脚本，后者必须返回 `script.compile.error`。用 7 和 8 分别试运行同一判断，结果为真和假。
2. 保存草稿后按 key 回读正文。首次发布返回 `promoted=true`，再次发布为假。另存独立脚本并覆盖，旧接口应读到新正文及相同入口方法。
3. 经兼容入口编译并保存后，新接口回读正文，旧入口查缺失键返回 `script.null`。节点视图首次读取为空，连续两次写入后分别回读准确内容。

按 `artifacts/verify-flow-engine-api/api-scripts/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

脚本依赖在默认示例中开启。这里验证节点视图的即时读写，未将缓存命中当成重启后仍可读取的证明。
