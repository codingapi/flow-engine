# 转办、委派、退回与加减签

> 模块 `app-mobile` · 范围为审批人员调整和退回 · 前置 [审批详情](./approval.md)

## Sub-features

- `transfer` 转办给发起人。
- `delegate` 委派给发起人。
- `back` 选择开始节点，提交退回意见，检查原审批与新待办。
- `add` 增加顺序审批人并核对其进入审批队列。
- `reduce` 移除后续审批人，核对菜单变化和最终完成状态。

## How to get to it (user POV)

张三打开待办详情，点「更多操作」。按场景点「转办」「委派」「退回」「加签」或「减签」，在底部弹窗选人或选节点后点「确定」。

## Driving it with mobile.mjs

```bash
.claude/skills/verify-flow-mobile/scripts/mobile.mjs --run-id mobile-routing --feature routing --port 19448
```

1. 转办和委派各用独立待办。选 `admin` 并提交意见。张三的记录应为已办，换 `admin` 从待办打开同一实例，核对收到审批节点待办。
2. 退回时点「开始节点」，填写「移动端退回」。应提交成功，张三记录转为已办，发起人收到开始节点待办。
3. 加签选 `admin`，重开张三待办，在「减签」候选中应能找到 `admin`。
4. 对张三、李四顺序审批的实例减签李四。重开后「更多操作」应无「减签」，张三通过后实例直接完成。

## Gotchas

- 单人待办不会提供「减签」，要先加签或配置多人审批。顺序审批中新增的后续人员可能尚未收到可见待办。
- 退回时选择器可能发送数组形式的 `advice.backNodeId`，服务端要求字符串。出现 HTTP 400 时，核对 `back/steps.jsonl` 的请求体、解析异常及原记录状态，按失败记录。禁止改写请求替代界面操作。
