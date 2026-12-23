# CI 门禁说明

本文说明 `codingapi/flow-engine` 仓库的三条 CI 关卡：触发条件、判定规则、失败动作与软门禁口径。所有关卡均为离线、确定性、机器判定，不依赖外部服务或模型；实现见 [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) 与 [`scripts/ci/check_regression_guard.sh`](../scripts/ci/check_regression_guard.sh)。

## 关卡总览

| 关卡 | 触发 | 判定 | 失败动作 | 口径 |
|---|---|---|---|---|
| `Build & Test` | `push` / `pull_request` 目标 `main`、`dev`；`workflow_dispatch` | `./mvnw test -P travis` 全部通过 | 该 check 红，评审不放行 | 软门禁 |
| `Check framework dependency boundary` | 随 `Build & Test` job 运行，触发同上 | `flow-engine-framework` 的 compile 依赖树不得出现 `springboot-script-(framework\|infra\|starter)` | 该 check 红，评审不放行 | 软门禁 |
| `regression-guard` | `pull_request` 目标 `main`、`dev` 自动运行；`workflow_dispatch` 手动运行；不随 `push` 运行、不设定时任务 | bug 修复类 PR 必须包含至少一个新增或修改的 `**/src/test/**` 测试文件 | 该 check 红，评审不放行 | 软门禁（与 `p0-blocking-lint` 同口径） |

**软门禁口径**：以上关卡不在仓库层面强制拦截合入，而是作为评审前置条件——对应 check 为红时评审不放行；修复后重新触发并转绿方可合入。

## 1. Build & Test

- **触发**：`push` / `pull_request` 指向 `main` 或 `dev`；支持 `workflow_dispatch`。
- **判定**：先安装固定版本的 `springboot-script`，再依次执行依赖边界检查、`./mvnw clean compile -P travis`、`./mvnw test -P travis`、覆盖率上传与 `./mvnw install -P travis -DskipTests`。任一非零退出即失败。
- **失败动作**：check 变红，评审不放行，按日志修复后重跑。
- **说明**：既有步骤行为保持不变。

## 2. Check framework dependency boundary

- **触发**：作为 `Build & Test` job 内的一个步骤运行，触发条件与 `Build & Test` 相同。
- **判定**：对 `flow-engine-framework` 执行 `./mvnw -q -pl flow-engine-framework dependency:tree -Dscope=compile`，若输出匹配 `springboot-script-(framework|infra|starter)` 则失败；否则输出 `framework script dependency boundary OK`。规则来源见 issue #326：framework 只允许依赖脚本 annotation，执行/存储必须经 Gateway 下沉到 `flow-engine-starter-infra/script`。
- **失败动作**：check 变红，评审不放行；需移除越界依赖或改为经 Gateway 调用。

## 3. regression-guard

- **触发**：`pull_request` 目标为 `main` 或 `dev` 时自动运行（独立 job，与 `Build & Test` 并列）；支持 `workflow_dispatch` 手动传入 `pr_branch` / `pr_body` / `base_ref` 运行；不随 `push` 运行，不设定时任务。
- **判定脚本**：`scripts/ci/check_regression_guard.sh`（纯 shell + git diff，离线、确定性）。
  - **识别 bug 修复**（满足任一即可）：
    - 分支名匹配 `fix/issue-<n>`（`<n>` 为数字，允许后续后缀，如 `fix/issue-999-demo`）；
    - PR body 含 `Closes #<n>`、`Fixes #<n>`（不区分大小写）或 `fix/issue-<n>`。
  - **bug 修复类 PR**：以 `git diff --diff-filter=AM --name-only <merge-base>...HEAD` 取新增/修改文件列表，必须至少有一个路径匹配 `**/src/test/**`；缺失则输出触发条件（分支/PR body 关联）与原因（缺少 `src/test` 改动）并 `exit 1`。
  - **非 bug 修复类 PR**（docs、feature、重构等未关联 bug issue）：直接通过，`exit 0`。
  - **输出**：通过为 `OK: regression guard passed`；失败为 `FAIL: regression guard blocked: ...` 并 `exit 1`。
- **job 步骤**：先运行 `scripts/ci/test_check_regression_guard.sh` 自测（临时 git 仓库 fixture 覆盖正负例），再拉取基线分支、生成 PR diff 并调用判定脚本检查实际 PR。
- **失败动作**：check 变红，评审不放行；在 PR 中补充回归测试（`src/test` 下新增或修改用例）后重新运行转绿。
- **人工验收边界**：bug 修复 PR 的「先红后绿实跑输出」仍按 `fix-worker-spec` 交付硬条件走人工验收，不在 CI 中自动化证明 red；`regression-guard` 只保证存在 `src/test` 改动。

## 本地验证

```bash
# 运行脚本自测（正负例 fixture）
bash scripts/ci/test_check_regression_guard.sh

# 对当前分支相对 dev 的 diff 手动执行检查
git fetch origin dev
BASE_SHA=$(git merge-base origin/dev HEAD)
git diff --diff-filter=AM --name-only "$BASE_SHA" HEAD > /tmp/pr-diff.txt
bash scripts/ci/check_regression_guard.sh \
  --branch "$(git rev-parse --abbrev-ref HEAD)" \
  --body "Closes #999" \
  --diff-file /tmp/pr-diff.txt
```