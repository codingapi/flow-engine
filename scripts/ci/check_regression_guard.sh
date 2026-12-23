#!/usr/bin/env bash
# regression-guard：bug 修复类 PR 必须包含至少一个新增或修改的测试文件（**/src/test/**）。
# 纯 shell + git diff 输出判定，离线、确定性、不依赖网络。
set -euo pipefail

usage() {
  cat <<'EOF'
用法:
  check_regression_guard.sh [--branch <分支名>] [--body <PR描述> | --body-file <文件>]
                            [--diff-file <文件>]

输入来源优先级: 命令行参数 > 环境变量 > 标准输入（仅 diff 支持）
  --branch      PR 分支名，默认取环境变量 PR_BRANCH
  --body        PR 描述文本，默认取环境变量 PR_BODY
  --body-file   PR 描述文件（与 --body 二选一），默认取环境变量 PR_BODY_FILE
  --diff-file   `git diff --diff-filter=AM --name-only <base>...HEAD` 的输出文件，
                默认取环境变量 DIFF_FILE；未提供时若标准输入非终端则从标准输入读取

退出码:
  0  通过（非 bug 修复，或 bug 修复且包含 src/test 改动）
  1  判定为 bug 修复但缺少 src/test 改动，或输入/环境错误
EOF
}

branch="${PR_BRANCH:-}"
body="${PR_BODY:-}"
body_file="${PR_BODY_FILE:-}"
diff_file="${DIFF_FILE:-}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --branch)
      [[ $# -ge 2 ]] || { echo "FAIL: regression guard: --branch 缺少参数值" >&2; exit 1; }
      branch="$2"; shift 2 ;;
    --body)
      [[ $# -ge 2 ]] || { echo "FAIL: regression guard: --body 缺少参数值" >&2; exit 1; }
      body="$2"; body_file=""; shift 2 ;;
    --body-file)
      [[ $# -ge 2 ]] || { echo "FAIL: regression guard: --body-file 缺少参数值" >&2; exit 1; }
      body_file="$2"; body=""; shift 2 ;;
    --diff-file)
      [[ $# -ge 2 ]] || { echo "FAIL: regression guard: --diff-file 缺少参数值" >&2; exit 1; }
      diff_file="$2"; shift 2 ;;
    -h|--help)
      usage; exit 0 ;;
    *)
      echo "FAIL: regression guard: 未知参数 '$1'" >&2; exit 1 ;;
  esac
done

if [[ -n "$body_file" ]]; then
  if [[ ! -f "$body_file" ]]; then
    echo "FAIL: regression guard: PR body 文件不存在: $body_file" >&2
    exit 1
  fi
  body="$(cat "$body_file")"
fi

# 判定是否属于 bug 修复：分支名或 PR body 满足任一条件。
branch_trigger=""
if [[ "$branch" =~ ^fix/issue-[0-9]+ ]]; then
  branch_trigger="分支 '$branch'"
fi

body_trigger=""
if [[ -n "$body" ]] && printf '%s\n' "$body" | grep -Eiq '(^|[^[:alnum:]_])(closes|fixes)[[:space:]]+#[0-9]+|(^|[^[:alnum:]_])fix/issue-[0-9]+'; then
  matched="$(printf '%s\n' "$body" | grep -Eio '(closes|fixes)[[:space:]]+#[0-9]+|fix/issue-[0-9]+' | head -n 1 || true)"
  body_trigger="PR body 关联 '$matched'"
fi

if [[ -z "$branch_trigger" && -z "$body_trigger" ]]; then
  echo "OK: regression guard passed"
  exit 0
fi

trigger_desc="$branch_trigger"
if [[ -n "$body_trigger" ]]; then
  trigger_desc="${trigger_desc:+$trigger_desc; }$body_trigger"
fi

# 读取 PR diff 的变更文件列表（新增/修改）。
changed_files=""
if [[ -n "$diff_file" ]]; then
  if [[ ! -f "$diff_file" ]]; then
    echo "FAIL: regression guard: diff 文件不存在: $diff_file" >&2
    exit 1
  fi
  changed_files="$(cat "$diff_file")"
elif [[ ! -t 0 ]]; then
  changed_files="$(cat)"
else
  echo "FAIL: regression guard: 判定为 bug 修复（触发: $trigger_desc）但未提供 PR diff，无法检查 src/test 改动（请通过 --diff-file、DIFF_FILE 或标准输入传入）" >&2
  exit 1
fi

if printf '%s\n' "$changed_files" | grep -Eq '(^|/)src/test/'; then
  echo "OK: regression guard passed"
  exit 0
fi

echo "FAIL: regression guard blocked: bug 修复缺少回归测试"
echo "  触发: $trigger_desc"
echo "  原因: PR diff 未包含任何新增或修改的测试文件（需有路径匹配 **/src/test/** 的改动）"
exit 1