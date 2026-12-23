#!/usr/bin/env bash
# check_regression_guard.sh 的本地自测：为每个用例创建临时 git 仓库合成 diff，验证正负例判定。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
CHECK="$SCRIPT_DIR/check_regression_guard.sh"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

CASE_COUNT=0
FAIL_COUNT=0

assert_case() {
  local name="$1" branch="$2" body="$3" change="$4" expect="$5" must_contain="$6" body_mode="${7:-arg}"

  CASE_COUNT=$((CASE_COUNT + 1))
  local repo="$TMP_DIR/$name"
  mkdir -p "$repo/flow-engine-framework/src/main/java/demo"
  git -C "$repo" init -q -b main
  git -C "$repo" config user.email "ci@example.com"
  git -C "$repo" config user.name "ci"
  printf 'class Demo {}\n' > "$repo/flow-engine-framework/src/main/java/demo/Demo.java"
  printf '# README\n' > "$repo/README.md"
  git -C "$repo" add .
  git -C "$repo" commit -qm "init"
  local base_sha
  base_sha="$(git -C "$repo" rev-parse HEAD)"

  case "$change" in
    test)
      mkdir -p "$repo/flow-engine-framework/src/test/java/demo"
      printf 'class DemoTest {}\n' > "$repo/flow-engine-framework/src/test/java/demo/DemoTest.java"
      git -C "$repo" add -A
      ;;
    main-only)
      printf '// bug fix\n' >> "$repo/flow-engine-framework/src/main/java/demo/Demo.java"
      git -C "$repo" add -A
      ;;
    docs-only)
      printf 'docs\n' >> "$repo/README.md"
      git -C "$repo" add -A
      ;;
    *)
      echo "FAIL $name: 未知 fixture 类型 '$change'"
      FAIL_COUNT=$((FAIL_COUNT + 1))
      return
      ;;
  esac
  git -C "$repo" commit -qm "$change"
  git -C "$repo" diff --diff-filter=AM --name-only "$base_sha" HEAD > "$repo/pr.diff"

  local out="" code=0
  set +e
  if [[ "$body_mode" == "file" ]]; then
    printf '%s' "$body" > "$repo/body.txt"
    out="$(bash "$CHECK" --branch "$branch" --body-file "$repo/body.txt" --diff-file "$repo/pr.diff" 2>&1)"
    code=$?
  else
    out="$(bash "$CHECK" --branch "$branch" --body "$body" --diff-file "$repo/pr.diff" 2>&1)"
    code=$?
  fi
  set -e

  local ok=1
  if [[ "$expect" == "pass" ]]; then
    [[ "$code" -eq 0 && "$out" == "OK: regression guard passed" ]] || ok=0
  else
    [[ "$code" -eq 1 ]] || ok=0
  fi
  if [[ -n "$must_contain" ]] && ! printf '%s\n' "$out" | grep -Fq -- "$must_contain"; then
    ok=0
  fi

  if [[ "$ok" -eq 1 ]]; then
    echo "PASS $name (exit=$code)"
  else
    echo "FAIL $name (exit=$code, expect=$expect)"
    echo "     output: $out"
    FAIL_COUNT=$((FAIL_COUNT + 1))
  fi
}

# 正例 1：bug 关联（分支 + body）且有 src/test 改动 -> OK
assert_case "bugfix_with_test" \
  "fix/issue-999-demo" "Closes #999" "test" "pass" "OK: regression guard passed"

# 正例 2：无 issue 关联的 docs-only -> OK
assert_case "docs_only_no_issue" \
  "docs/readme-update" "docs: update readme intro" "docs-only" "pass" "OK: regression guard passed"

# 正例 3：仅分支关联 bug issue 且有 src/test 改动 -> OK
assert_case "fix_branch_with_test" \
  "fix/issue-77-demo" "" "test" "pass" "OK: regression guard passed"

# 负例 1：fix/issue-999-demo 只改 src/main 无测试 -> exit 1 且报出分支与缺失原因
assert_case "fix_branch_main_only" \
  "fix/issue-999-demo" "" "main-only" "fail" "fix/issue-999-demo"
assert_case "fix_branch_main_only_reason" \
  "fix/issue-999-demo" "" "main-only" "fail" "**/src/test/**"

# 负例 2：PR body 含 Closes #999 但无 src/test 改动 -> exit 1
assert_case "body_closes_main_only" \
  "feature/demo-change" "Closes #999" "main-only" "fail" "Closes #999"

# 负例 3：PR body 通过文件传入且含 fix/issue-123 但无 src/test 改动 -> exit 1
assert_case "body_file_ref_main_only" \
  "feature/another-change" "关联 fix/issue-123" "main-only" "fail" "fix/issue-123" "file"

if [[ "$FAIL_COUNT" -ne 0 ]]; then
  echo "FAILED: $FAIL_COUNT/$CASE_COUNT regression-guard self-test cases failed"
  exit 1
fi
echo "OK: all $CASE_COUNT regression-guard self-test cases passed"