# 规范（Conventions）

> 🔄 此文件由 `rebuild_pkr_index.py` 自动生成，请勿手动编辑。

## ✅ 已实现

| 名称 | 模块 | 描述 | 范围 | 来源 |
|------|------|------|------|------|
| [design/model-design](./design/model-design.md) | design | 模型设计三层法 — 职责 → 抽象 → 实现；垂直按 DDD 分层（业务/数据/技术），水平按包/类/方法递归；以易维护与可验证为验收 | 通用 | 项目自有 |
| [domain/operator-identity](./domain/operator-identity.md) | domain | 多身份语义契约 — 参与人相等与参与人键各只有一个定义点；匹配模式只改判定不改存储键格式；P0~P5 分批收敛 | `com.codingapi.flow.operator` 及其调用方 | 项目自有 |
| [workflow/github-issue](./workflow/github-issue.md) | workflow | GitHub Issue 标准处理流程 — 定位分析 → 回复 issue → worktree 修复 → 推送特性分支 → 推送后回复 | 通用 | 项目自有 |

---

**统计**: 共 3 篇 — 已实现 3 / 计划中 0 / 已废弃 0
