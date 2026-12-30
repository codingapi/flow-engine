# 登录与操作身份

> 模块 `app-mobile` · 范围为首页与登录表单 · 前置 [全新实例](./README.md)

## Sub-features

- `login` 检查匿名访问、密码错误、登录成功、刷新后进入待办中心和首页入口范围。
- `identity` 检查未更改时禁止确认、取消选择、切换部门、恢复默认、跨标签同步与跨身份待办。

## How to get to it (user POV)

在 `/#/` 点「待办中心」检查未登录状态，再从首页打开「登陆界面」。在 `/#/login` 输入用户名和密码，点「登陆」。回到首页点「操作身份」卡片的「切换」。

## Driving it with mobile.mjs

```bash
.claude/skills/verify-flow-mobile/scripts/mobile.mjs --run-id mobile-access --feature access --port 19441
```

1. 未登录时不得返回待办数据。给 `user1` 输错密码后，登录响应应失败，页面留在表单且未写入登录凭据。用 `123456` 重试，刷新后应能看到张三的待办。
2. 不改身份时「确定」应禁用。点「部门1（department1）」后点遮罩取消，卡片仍显示「默认身份」。
3. 另开同一浏览器上下文的首页。依次切到部门一、部门二和默认身份，每次都核对两个首页，并在待办中心检查列表请求的 `X-Operator-Identity`。张三始终看到默认身份与 `department1` 的记录。

## Gotchas

- 首页没有单独的「审批界面」按钮。必须从记录列表打开详情。
- 切回默认身份后，请求头的值为空字符串。核查办理时的实际身份见 [跨身份通过](./approval.md)。
