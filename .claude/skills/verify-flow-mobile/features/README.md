# 移动示例功能地图

> 模块 `app-mobile` · 范围为首页、登录、待办中心及审批界面 · 前置 [启动与取证](../SKILL.md)

| 功能页 | 分组 | 场景编号 | 入口 |
|---|---|---|---|
| [登录与操作身份](./access.md) | `access` | `login`、`identity` | 首页、登陆界面 |
| [待办中心](./inbox.md) | `inbox` | `lists`、`notify` | 待办、已办、抄送、全部 |
| [表单保存与审批](./approval.md) | `approval` | `save`、`pass`、`reject` | 待办详情底栏 |
| [转办、委派、退回与加减签](./routing.md) | `routing` | `transfer`、`delegate`、`back`、`add`、`reduce` | 更多操作 |
| [表单类型与自定义按钮](./configuration.md) | `configuration` | `fields`、`custom` | 流程详情、更多操作 |
| [签名、分支选人与合并审批](./decisions.md) | `decisions` | `signed`、`manual`、`merged` | 通过、逐条审批、批量审批 |
| [或签与父子流程记录](./history.md) | `history` | `any`、`family` | 流程记录 |
| [催办、撤回与重新发起](./management.md) | `management` | `urge`、`revoke`、`reissue` | 管理员已办、全部 |

## 前置与证据

使用示例账号 `admin/admin`、`user1/123456`（张三）、`user2/123456`（李四）。全新示例库的「身份标识验证流程」分别投给张三默认身份、张三部门一、李四部门二。其余测试流程均由助手在本次实例单独创建。

分组命令使用独立运行编号。重复执行时更换 `--run-id`。按 `artifacts/verify-flow-mobile/<run-id>/<分组>/<场景编号>/` 查看每一条路径的操作与结果。失败不能以其他端或其他路径通过抵消。

## 覆盖边界

本地图验证移动网页的用户操作，不覆盖手机系统或真机兼容性。流程设计、用户管理、发起入口及模拟流程详见 [PC 功能地图](../../verify-flow-engine/features/README.md)，接口行为见 [API 地图](../../verify-flow-engine-api/features/README.md)。
