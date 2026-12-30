# 登录与用户管理

> 模块为示例应用 REST 接口，范围为登录与用户管理。前置见[验证说明](../SKILL.md)。

示例系统维护账号，登录者查询同步权限。

## Sub-features

- `accounts-login` 登录成功后可带身份查询，错误密码会被拒绝。
- `accounts-members` 创建、编辑并删除验证用户，每次重新查列表。
- `accounts-permission` 普通账号升为流程管理员，重新登录后可同步。

## How to get to it (user POV)

- 登录使用 `POST /user/login`，用户列表走 `GET /api/user/list`。
- 维护用户使用 `POST /api/user/save` 和 `POST /api/user/remove`，查看权限使用 `GET /api/query/workflow/permission/forceSync`。

## Driving it with verify-api

从仓库根目录运行。命令自动创建独立数据库，验证后关闭该实例。

```bash
.claude/skills/verify-flow-engine-api/scripts/verify-api --run-id api-accounts --feature accounts --port 19452
```

1. 错误密码必须返回 `login.error`。管理员权限为真，张三权限为假。
2. 创建「测试员」后确认新账号可登录但无同步权限，将姓名改为「流程管理员」并打开管理员标记。
3. 从列表回读姓名与标记，再重新登录，确认权限变为真。按创建时分配的 ID 删除，列表中应找不到该账号。

按 `artifacts/verify-flow-engine-api/api-accounts/summary.json` 的 `steps[].file` 查看对应请求与回读结果。

## Gotchas

编辑账号时需提交密码。只在全新隔离库创建演示账号，令牌与密码不会写入自动化报告。
