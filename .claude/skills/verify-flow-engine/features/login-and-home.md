# 登录与首页导航

> 模块 `app-pc` · 范围为登录与首页导航 · 前置见[验证说明](../SKILL.md)。

登录页用账号密码换取 token，成功后进入首页；首页提供各业务模块入口，隐藏路由 `/mock` 只对流程管理员开放。

## Sub-features

- `login-open` 打开 `#/login`，渲染 `Login Page` 表单。
- `login-fail` 密码错误时停留登录页并提示 `Bad credentials`，不写入 token。
- `login-success` 正确账号登录后写入 `localStorage.token`，提示 `login success`，跳转首页 `#/`。
- `home-nav` 首页按钮进入 用户管理 / 流程设计 / 待办中心 / 登陆界面。
- `unauth-redirect` 没有前端路由守卫；无 token 或 token 失效时，业务页发起接口请求并收到 `token.expire`/`token.error` 后重定向到 `#login`，提示「登录已过期，请退出再重新打开」。
- `mock-route` 隐藏路由 `#/mock` 的 mock 接口只允许具有流程管理员角色（`isFlowManager`）的用户；示例中 `admin` 是流程管理员，不是按用户名判断。

## How to get to it (user POV)

- 浏览器打开 `http://127.0.0.1:19090/#/login`。
- 在 `username:` 和 `password:` 输入框填写账号密码，点击 `Login`。
- 登录后首页标题为 `Flow-Engine Home Page`，按钮有 `登陆界面`、`用户管理`、`流程设计`、`待办中心`。
- 隐藏路由：地址栏打开 `http://127.0.0.1:19090/#/mock`，或在流程设计页点击 `流程模拟`（会新开标签页）。

## Driving it with control-flow-engine

从仓库根目录执行，使用独立数据库与浏览器，自动检查并清理实例。重复执行请换用新的运行编号。

```bash
.claude/skills/verify-flow-engine/scripts/pc.mjs --run-id pc-login-and-home --feature login-and-home --port 19421
```

先故意输错密码，再成功登录。核对首页全部按钮的落地页、全新浏览器上下文的未登录重定向以及管理员模拟入口。

### 分步定位

手工分步演示的前提如下。

- 本次验证启动的全新实例，`doctor --run-id proof` 全部通过。
- 浏览器 profile 无 `token`；若复用已有 run，先执行 `browser eval --js "localStorage.clear()"`。

- **打开登录页。** 导航到 `#/login` 并等待表单。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/login" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：快照出现 `heading "Login Page"`、`textbox "username:"`、`textbox "password:"`、`button "Login"`。
- **登录失败。** 用错误密码提交。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value user1 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value wrong --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Bad credentials" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "localStorage.getItem('token')" --run-id proof`
  - 结果：页面显示 `Bad credentials`，`token` 为 `null`，URL 仍在 `#/login`。
- **登录成功。** 修正密码后提交 `user1`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value 123456 --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "({token: !!localStorage.getItem('token'), hash: location.hash})" --run-id proof`
  - 结果：快照出现 `heading "Flow-Engine Home Page"` 与四个导航按钮、`login success` 提示；`token: true`，`hash` 为 `#/`。
- **首页导航。** 依次点击首页按钮并核对落地页，每次用地址栏 hash 回到首页。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --path artifacts/verify-flow-engine/proof/login-and-home/home.txt --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/login-and-home/home.png --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "用户管理" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "创建用户" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "流程设计" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "创建流程" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "待办中心" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "我的待办" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name "登陆界面" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
- **未登录重定向。** 仅在本次隔离实例清空登录状态，再访问业务页。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser eval --js "localStorage.clear()" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/todo" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "登录已过期，请退出再重新打开" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Login Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser url --run-id proof`
  - 结果：URL 变为 `http://127.0.0.1:19090/#login`，页面渲染登录表单并出现「登录已过期，请退出再重新打开」提示。
- **隐藏路由权限。** 以管理员登录后访问 `#/mock`。
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "username:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser fill --role textbox --name "password:" --value admin --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser click --role button --name Login --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "Flow-Engine Home Page" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser navigate --url "http://127.0.0.1:19090/#/mock" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser wait --text "模拟流程测试" --run-id proof`
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser snapshot --run-id proof`
  - 结果：出现 `heading "模拟流程测试"`、待办 Tab、`发起流程`、`关闭模拟`。非管理员（如 `user1`）访问 `#/mock` 时正文为空，只弹出短暂错误提示 `Access denied to operation: 张三`。
- **证据。**
  - `.claude/skills/verify-flow-engine/scripts/control-flow-engine browser screenshot --path artifacts/verify-flow-engine/proof/login-and-home/mock-admin.png --run-id proof`

## Gotchas

- 表单标签是英文带冒号的 `username:`、`password:`，提交按钮是 `Login`；错误提示是后端原文 `Bad credentials`。
- 未登录访问业务页时跳转目标是没有斜杠的 `#login`，且由业务接口返回 token 失效触发，不是路由守卫；登录页仍能渲染，但右下角「操作身份（演示）」卡片会因 hash 不以 `#/login` 开头而出现，这是现有行为。
- 登录页密码输入框是未掩码的明文 input；验证时按 `textbox "password:"` 定位即可。
- 通过页面按钮登录后走 SPA 路由，不会触发 hashchange 监听，右下角身份卡片可能不显示；执行 `browser reload` 或从地址栏重新打开业务 hash 后才会渲染。
- 首页没有退出登录按钮。切换账号需要清空 `localStorage`，再打开 `#/login` 并 `browser reload`。
- Token 存在 `localStorage.token`，请求头 `Authorization` 直接放原始 token，没有 `Bearer` 前缀。
- `browser navigate` 只改变 hash 时可能不重新加载文档；需要重新初始化前端时用 `browser reload`。
- `/#/mock` 不在首页导航里；`admin` 是流程管理员，`user1`/`user2` 访问会得到短暂 `Access denied to operation: <姓名>` toast 且页面正文为空。
