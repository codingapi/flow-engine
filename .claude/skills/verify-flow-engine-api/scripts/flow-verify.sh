#!/usr/bin/env bash
# flow-engine 本地验证助手：启动、体检、请求、证据捕获与清理。
# 所有临时数据（H2、日志、token）都在 /tmp/flow-engine-verify/run-<id> 下，
# 证据保存在 .claude/skills/verify-flow-engine-api/evidence/<id>/ 下，清理时不会删除证据。
set -euo pipefail
umask 077

SKILL_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REPO_DIR="$(cd "$SKILL_DIR/../../.." && pwd)"
STATE_ROOT="${FLOW_VERIFY_STATE_ROOT:-/tmp/flow-engine-verify}"

log() { printf '%s\n' "$*" >&2; }
die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }

sha256_file() {
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    sha256sum "$1" | awk '{print $1}'
  fi
}

resolve_jar() {
  if [ -n "${FLOW_VERIFY_JAR:-}" ]; then
    printf '%s\n' "$FLOW_VERIFY_JAR"
    return
  fi
  ls -t "$REPO_DIR"/flow-engine-example/target/flow-engine-example-*.jar 2>/dev/null \
    | grep -v '\.original$' | head -n 1 || true
}

free_port() {
  python3 - <<'PY'
import socket
s = socket.socket()
s.bind(("127.0.0.1", 0))
print(s.getsockname()[1])
s.close()
PY
}

current_run_id() {
  if [ -n "${FLOW_VERIFY_RUN_ID:-}" ]; then
    printf '%s\n' "$FLOW_VERIFY_RUN_ID"
    return
  fi
  [ -f "$STATE_ROOT/current" ] || die "no active verification run; run '$0 launch' first"
  cat "$STATE_ROOT/current"
}

load_state() {
  RUN_ID="$(current_run_id)"
  RUN_DIR="$STATE_ROOT/run-$RUN_ID"
  [ -f "$RUN_DIR/state.env" ] || die "state not found for run $RUN_ID ($RUN_DIR/state.env); run '$0 launch' first"
  # shellcheck disable=SC1090
  source "$RUN_DIR/state.env"
  BASE_URL="http://127.0.0.1:$PORT"
  EVIDENCE_DIR="${EVIDENCE_DIR:-$SKILL_DIR/evidence/$RUN_ID}"
}

save_state() {
  mkdir -p "$RUN_DIR"
  {
    printf 'RUN_ID=%q\n' "$RUN_ID"
    printf 'PORT=%q\n' "$PORT"
    printf 'PID=%q\n' "$PID"
    printf 'JAR=%q\n' "$JAR"
    printf 'JAR_SHA=%q\n' "$JAR_SHA"
    printf 'GIT_HEAD=%q\n' "$GIT_HEAD"
    printf 'RUN_DIR=%q\n' "$RUN_DIR"
    printf 'EVIDENCE_DIR=%q\n' "$EVIDENCE_DIR"
    printf 'LOG_FILE=%q\n' "$LOG_FILE"
  } > "$RUN_DIR/state.env"
}

login_response() {
  local user="$1" pass="$2"
  local body
  body=$(python3 -c 'import json,sys; print(json.dumps({"username":sys.argv[1],"password":sys.argv[2]}))' "$user" "$pass")
  curl -sS --max-time 5 -X POST "$BASE_URL/user/login" \
    -H 'Content-Type: application/json' --data-binary "$body"
}

token_from_response() {
  python3 -c 'import json,sys
try:
    d = json.load(sys.stdin)
except Exception:
    sys.exit(1)
if d.get("success") and isinstance(d.get("data"), dict) and d["data"].get("token"):
    print(d["data"]["token"])
else:
    sys.exit(1)'
}

ensure_admin_token() {
  if [ ! -s "$RUN_DIR/token.admin" ]; then
    local resp tok
    resp="$(login_response admin admin)"
    tok="$(printf '%s' "$resp" | token_from_response)" || die "admin login failed: $resp"
    printf '%s' "$tok" > "$RUN_DIR/token.admin"
  fi
}

current_token() {
  local file
  if [ -n "${VERIFY_ACTOR:-}" ]; then
    file="$RUN_DIR/token.$VERIFY_ACTOR"
  else
    file="$RUN_DIR/token.current"
  fi
  [ -s "$file" ] || die "no token at $file; run '$0 login <user> <pass>' first"
  cat "$file"
}

auth_headers() {
  printf 'Authorization: %s\n' "$(current_token)"
  if [ -n "${FLOW_VERIFY_IDENTITY:-}" ]; then
    printf 'X-Operator-Identity: %s\n' "$FLOW_VERIFY_IDENTITY"
  fi
}

cmd_launch() {
  mkdir -p "$STATE_ROOT"
  if [ -f "$STATE_ROOT/current" ]; then
    local old_id old_dir old_pid
    old_id="$(cat "$STATE_ROOT/current")"
    old_dir="$STATE_ROOT/run-$old_id"
    if [ -f "$old_dir/state.env" ]; then
      # shellcheck disable=SC1090
      old_pid="$(. "$old_dir/state.env" && printf '%s' "${PID:-}")"
      if [ -n "$old_pid" ] && kill -0 "$old_pid" 2>/dev/null; then
        die "verification instance already running (RUN_ID=$old_id, PID=$old_pid); run '$0 cleanup' first"
      fi
    fi
  fi

  RUN_ID="${FLOW_VERIFY_RUN_ID:-$(date +%Y%m%d-%H%M%S)-$$}"
  RUN_DIR="$STATE_ROOT/run-$RUN_ID"
  EVIDENCE_DIR="${FLOW_VERIFY_EVIDENCE_DIR:-$SKILL_DIR/evidence/$RUN_ID}"
  LOG_FILE="$RUN_DIR/app.log"
  PORT="${FLOW_VERIFY_PORT:-$(free_port)}"
  BASE_URL="http://127.0.0.1:$PORT"

  local jar
  jar="$(resolve_jar)"
  if [ "${FLOW_VERIFY_REBUILD:-0}" = "1" ] || [ -z "$jar" ] || [ ! -f "$jar" ]; then
    log "building flow-engine-example offline ..."
    (cd "$REPO_DIR" && ./mvnw -o -q -pl flow-engine-example -am package -DskipTests)
    jar="$(resolve_jar)"
  fi
  [ -n "$jar" ] && [ -f "$jar" ] || die "flow-engine-example jar not found; build with ./mvnw -o -q -pl flow-engine-example -am package -DskipTests"
  JAR="$jar"
  JAR_SHA="$(sha256_file "$JAR")"
  GIT_HEAD="$(git -C "$REPO_DIR" rev-parse HEAD 2>/dev/null || echo unknown)"

  mkdir -p "$RUN_DIR" "$EVIDENCE_DIR"

  (
    cd "$RUN_DIR"
    nohup java -jar "$JAR" \
      --server.address=127.0.0.1 --server.port="$PORT" \
      --spring.datasource.url="jdbc:h2:file:$RUN_DIR/example.db" \
      --spring.jpa.show-sql=false \
      >"$LOG_FILE" 2>&1 &
    echo $! > "$RUN_DIR/app.pid"
  )
  for _ in $(seq 1 50); do
    [ -s "$RUN_DIR/app.pid" ] && break
    sleep 0.1
  done
  PID="$(cat "$RUN_DIR/app.pid")"
  save_state
  printf '%s\n' "$RUN_ID" > "$STATE_ROOT/current"

  local ready=0 timeout="${FLOW_VERIFY_TIMEOUT:-90}"
  for _ in $(seq 1 "$timeout"); do
    if ! kill -0 "$PID" 2>/dev/null; then
      log "process exited before becoming ready; see $LOG_FILE"
      tail -n 40 "$LOG_FILE" >&2 || true
      break
    fi
    if grep -q "Started ServerApplication" "$LOG_FILE" 2>/dev/null; then
      local resp tok
      resp="$(login_response admin admin 2>/dev/null || true)"
      if tok="$(printf '%s' "$resp" | token_from_response 2>/dev/null)"; then
        # Ready means usable: seed runners (admin/user1/user2 + identity-demo) have finished.
        local seeded=0
        if curl -sS --max-time 3 "$BASE_URL/api/query/workflow/list?current=1&pageSize=20" -H "Authorization: $tok" 2>/dev/null \
          | python3 -c 'import json,sys
d=json.load(sys.stdin); items=d.get("data",{}).get("list",[])
sys.exit(0 if d.get("success") and any(x.get("code")=="identity-demo" for x in items) else 1)' 2>/dev/null; then
          if curl -sS --max-time 3 "$BASE_URL/api/user/list?current=1&pageSize=50" -H "Authorization: $tok" 2>/dev/null \
            | python3 -c 'import json,sys
d=json.load(sys.stdin); accounts={x.get("account") for x in d.get("data",{}).get("list",[])}
sys.exit(0 if {"admin","user1","user2"} <= accounts else 1)' 2>/dev/null; then
            seeded=1
          fi
        fi
        if [ "$seeded" = "1" ]; then
          printf '%s' "$tok" > "$RUN_DIR/token.admin"
          printf '%s' "$tok" > "$RUN_DIR/token.current"
          ready=1
          break
        fi
      fi
    fi
    if grep -q "APPLICATION FAILED TO START" "$LOG_FILE" 2>/dev/null; then
      log "application failed to start; see $LOG_FILE"
      tail -n 40 "$LOG_FILE" >&2 || true
      break
    fi
    sleep 1
  done

  if [ "$ready" != "1" ]; then
    log "launch failed; cleaning up run $RUN_ID"
    cmd_cleanup >/dev/null 2>&1 || true
    exit 1
  fi

  printf 'RUN_ID=%s\nBASE_URL=%s\nPORT=%s\nPID=%s\nLOG_FILE=%s\nEVIDENCE_DIR=%s\n' \
    "$RUN_ID" "$BASE_URL" "$PORT" "$PID" "$LOG_FILE" "$EVIDENCE_DIR"
}

cmd_login() {
  load_state
  local user="${1:-}" pass="${2:-}"
  [ -n "$user" ] && [ -n "$pass" ] || die "usage: $0 login <username> <password>"
  local resp tok
  resp="$(login_response "$user" "$pass")"
  tok="$(printf '%s' "$resp" | token_from_response)" || die "login failed for $user: $resp"
  printf '%s' "$tok" > "$RUN_DIR/token.$user"
  printf '%s' "$tok" > "$RUN_DIR/token.current"
  printf 'logged in as %s\n' "$user"
}

cmd_doctor() {
  load_state
  local failures=0
  ok() { printf 'OK   %s\n' "$*"; }
  fail() { printf 'FAIL %s\n' "$*" >&2; failures=$((failures + 1)); }

  if kill -0 "$PID" 2>/dev/null; then ok "process $PID is alive"; else fail "process $PID is not running"; fi

  local owner
  owner="$(lsof -nP -iTCP:"$PORT" -sTCP:LISTEN -t 2>/dev/null | tr '\n' ' ' || true)"
  if printf ' %s ' "$owner" | grep -q " $PID "; then
    ok "port $PORT is owned by PID $PID"
  else
    fail "port $PORT is not owned by PID $PID (owners: ${owner:-none})"
  fi

  local cmdline
  cmdline="$(ps -p "$PID" -o command= 2>/dev/null || true)"
  if printf '%s' "$cmdline" | grep -Fq -- "-jar $JAR --server.address=127.0.0.1 --server.port=$PORT"; then
    ok "process command is flow-engine-example"
  else
    fail "process command does not look like flow-engine-example: $cmdline"
  fi
  if printf '%s' "$cmdline" | grep -q -- "--server.port=$PORT"; then
    ok "process was started with --server.port=$PORT"
  else
    fail "process is not bound to the recorded --server.port=$PORT"
  fi

  if [ -f "$JAR" ]; then
    local actual
    actual="$(sha256_file "$JAR")"
    if [ "$actual" = "$JAR_SHA" ]; then
      ok "jar sha256 matches launch state ($JAR_SHA)"
    else
      fail "jar changed since launch: $JAR"
    fi
  else
    fail "launched jar is missing: $JAR"
  fi

  if grep -q "Started ServerApplication" "$LOG_FILE" 2>/dev/null; then
    ok "startup marker present in $LOG_FILE"
  else
    fail "startup marker missing from $LOG_FILE"
  fi

  local resp tok
  resp="$(login_response admin admin 2>/dev/null || true)"
  if tok="$(printf '%s' "$resp" | token_from_response 2>/dev/null)"; then
    ok "admin/admin login succeeds"
  else
    fail "admin/admin login failed: $resp"
  fi

  if [ -n "${tok:-}" ]; then
    local workflows users
    workflows="$(curl -sS --max-time 5 "$BASE_URL/api/query/workflow/list?current=1&pageSize=20" -H "Authorization: $tok" || true)"
    if printf '%s' "$workflows" | python3 -c 'import json,sys
d=json.load(sys.stdin); items=d.get("data",{}).get("list",[])
sys.exit(0 if d.get("success") and any(x.get("code")=="identity-demo" for x in items) else 1)' 2>/dev/null; then
      ok "seeded workflow identity-demo is present"
    else
      fail "seeded workflow identity-demo not found"
    fi
    users="$(curl -sS --max-time 5 "$BASE_URL/api/user/list?current=1&pageSize=50" -H "Authorization: $tok" || true)"
    if printf '%s' "$users" | python3 -c 'import json,sys
d=json.load(sys.stdin); accounts={x.get("account") for x in d.get("data",{}).get("list",[])}
sys.exit(0 if {"admin","user1","user2"} <= accounts else 1)' 2>/dev/null; then
      ok "seeded users admin/user1/user2 are present"
    else
      fail "seeded users admin/user1/user2 not all present"
    fi
  fi

  if [ "$failures" -eq 0 ]; then
    printf 'DOCTOR OK run=%s base=%s git=%s\n' "$RUN_ID" "$BASE_URL" "$GIT_HEAD"
    return 0
  fi
  printf 'DOCTOR FAILED (%s checks failed) run=%s\n' "$failures" "$RUN_ID" >&2
  return 1
}

cmd_api() {
  load_state
  local method="${1:-}" path="${2:-}" body="${3:-}"
  [ -n "$method" ] && [ -n "$path" ] || die "usage: $0 api <METHOD> <PATH> [JSON_BODY|@file]"
  local args=(-sS -X "$method" "$BASE_URL$path")
  local header
  while IFS= read -r header; do
    [ -n "$header" ] && args+=(-H "$header")
  done < <(auth_headers)
  if [ -n "$body" ]; then
    args+=(-H 'Content-Type: application/json')
    if [[ "$body" == @* ]]; then
      args+=(--data-binary "@${body#@}")
    else
      args+=(--data-binary "$body")
    fi
  fi
  curl "${args[@]}"
}

cmd_capture() {
  load_state
  local name="${1:-}" method="${2:-}" path="${3:-}" body="${4:-}"
  [ -n "$name" ] && [ -n "$method" ] && [ -n "$path" ] || die "usage: $0 capture <name> <METHOD> <PATH> [JSON_BODY|@file]"
  mkdir -p "$EVIDENCE_DIR"
  local req="$EVIDENCE_DIR/$name.request.txt"
  local resp="$EVIDENCE_DIR/$name.response.json"
  local headers="$EVIDENCE_DIR/$name.headers.txt"
  local meta="$EVIDENCE_DIR/$name.meta.txt"

  {
    printf 'time: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    printf 'method: %s\n' "$method"
    printf 'path: %s\n' "$path"
    if [ -n "${VERIFY_ACTOR:-}" ]; then printf 'actor: %s\n' "$VERIFY_ACTOR"; fi
    if [ -n "${FLOW_VERIFY_IDENTITY:-}" ]; then printf 'identity: %s\n' "$FLOW_VERIFY_IDENTITY"; fi
    printf 'body: %s\n' "${body:-<empty>}"
  } > "$req"

  local args=(-sS -X "$method" "$BASE_URL$path" -D "$headers" -o "$resp" -w '%{http_code}')
  local header
  while IFS= read -r header; do
    [ -n "$header" ] && args+=(-H "$header")
  done < <(auth_headers)
  if [ -n "$body" ]; then
    args+=(-H 'Content-Type: application/json')
    if [[ "$body" == @* ]]; then
      args+=(--data-binary "@${body#@}")
    else
      args+=(--data-binary "$body")
    fi
  fi
  local status
  status="$(curl "${args[@]}")"
  {
    printf 'http_status: %s\n' "$status"
    printf 'response_file: %s\n' "$resp"
    printf 'headers_file: %s\n' "$headers"
  } > "$meta"
  printf 'captured %s (http_status=%s) -> %s\n' "$name" "$status" "$resp" >&2
  cat "$resp"
}

cmd_snapshot() {
  load_state
  local name="${1:-}"
  [ -n "$name" ] || die "usage: $0 snapshot <name> (reads stdin)"
  mkdir -p "$EVIDENCE_DIR"
  local out="$EVIDENCE_DIR/$name"
  cat > "$out"
  printf 'saved snapshot -> %s\n' "$out" >&2
}

cmd_evidence_dir() {
  load_state
  mkdir -p "$EVIDENCE_DIR"
  printf '%s\n' "$EVIDENCE_DIR"
}

cmd_user_id() {
  load_state
  ensure_admin_token
  local account="${1:-}"
  [ -n "$account" ] || die "usage: $0 user-id <account>"
  local token
  token="$(cat "$RUN_DIR/token.admin")"
  curl -sS "$BASE_URL/api/user/list?current=1&pageSize=200" -H "Authorization: $token" \
    | python3 -c 'import json,sys
account=sys.argv[1]
d=json.load(sys.stdin)
for u in d.get("data",{}).get("list",[]):
    if u.get("account")==account:
        print(u.get("id"))
        sys.exit(0)
sys.stderr.write("user not found: %s\n" % account)
sys.exit(1)' "$account"
}

cmd_workflow_id() {
  load_state
  ensure_admin_token
  local code="${1:-}"
  [ -n "$code" ] || die "usage: $0 workflow-id <code>"
  local token
  token="$(cat "$RUN_DIR/token.admin")"
  curl -sS "$BASE_URL/api/query/workflow/list?current=1&pageSize=200" -H "Authorization: $token" \
    | python3 -c 'import json,sys
code=sys.argv[1]
d=json.load(sys.stdin)
for w in d.get("data",{}).get("list",[]):
    if w.get("code")==code:
        print(w.get("id"))
        sys.exit(0)
sys.stderr.write("workflow not found: %s\n" % code)
sys.exit(1)' "$code"
}

cmd_cleanup() {
  load_state
  if kill -0 "$PID" 2>/dev/null; then
    local cmdline
    cmdline="$(ps -p "$PID" -o command= 2>/dev/null || true)"
    if printf '%s' "$cmdline" | grep -Fq -- "-jar $JAR --server.address=127.0.0.1 --server.port=$PORT"; then
      kill "$PID" 2>/dev/null || true
      for _ in $(seq 1 20); do
        kill -0 "$PID" 2>/dev/null || break
        sleep 0.5
      done
      if kill -0 "$PID" 2>/dev/null; then
        kill -9 "$PID" 2>/dev/null || true
        sleep 1
      fi
      printf 'stopped PID %s\n' "$PID"
    else
      die "PID $PID 命令与当前运行不符，保留临时库并拒绝停止"
    fi
  else
    printf 'process %s already stopped\n' "$PID"
  fi

  if [ "${FLOW_VERIFY_KEEP_RUN_DIR:-0}" = "1" ]; then
    printf 'kept run dir %s\n' "$RUN_DIR"
  else
    rm -rf "$RUN_DIR"
    printf 'removed run dir %s\n' "$RUN_DIR"
  fi

  if [ -f "$STATE_ROOT/current" ] && [ "$(cat "$STATE_ROOT/current")" = "$RUN_ID" ]; then
    rm -f "$STATE_ROOT/current"
  fi

  if [ -d "$EVIDENCE_DIR" ]; then
    printf 'evidence preserved: %s\n' "$EVIDENCE_DIR"
    find "$EVIDENCE_DIR" -type f | sort | sed 's/^/  /'
  else
    printf 'no evidence directory at %s\n' "$EVIDENCE_DIR"
  fi
}

usage() {
  cat <<'EOF'
Usage: flow-verify.sh <command> [args]

Commands:
  launch                                   启动隔离实例（临时 H2、随机端口）并写入状态
  doctor                                   只读体检：进程、端口归属、jar 版本、登录、种子数据
  login <username> <password>              登录并保存 token（默认使用最近一次登录的用户）
  api <METHOD> <PATH> [JSON_BODY|@file]    发送带认证头的请求
  capture <name> <METHOD> <PATH> [BODY]    发送请求并把请求/响应/头/状态保存到证据目录
  snapshot <name>                          从标准输入保存快照到证据目录
  evidence-dir                             输出当前运行的证据目录
  user-id <account>                        返回种子用户的数字 id（admin 权限查询）
  workflow-id <code>                       返回流程编码对应的流程 id（admin 权限查询）
  cleanup                                  停止本次 PID、删除临时运行目录；保留证据目录
EOF
}

case "${1:-}" in
  launch) cmd_launch ;;
  doctor) cmd_doctor ;;
  login) shift; cmd_login "$@" ;;
  api) shift; cmd_api "$@" ;;
  capture) shift; cmd_capture "$@" ;;
  snapshot) shift; cmd_snapshot "$@" ;;
  evidence-dir) cmd_evidence_dir ;;
  user-id) shift; cmd_user_id "$@" ;;
  workflow-id) shift; cmd_workflow_id "$@" ;;
  cleanup|stop) cmd_cleanup ;;
  *) usage; exit 1 ;;
esac
