#!/usr/bin/env bash
# Table test for develop-build-notify.sh with a fake gh. Runs in CI Gate (pr-checks.yml), in
# the notify job of develop-build.yml before the real notice, and locally:
#   bash .github/scripts/develop-build-notify-test.sh
#
# The fake gh logs every call, one per line, and answers from the environment:
#   FAKE_OPEN_ISSUE   number printed by `gh api repos/.../issues?...` (empty: no open issue)
#   FAKE_LAST_GREEN   sha printed by `gh run list` (empty: no green build yet)
#   FAKE_FAIL         `gh` fails when its arguments contain this text

set -u

NOTIFY="$(cd "$(dirname "$0")" && pwd)/develop-build-notify.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

mkdir "$WORK/bin"
cat > "$WORK/bin/gh" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$FAKE_LOG"
if [[ -n "${FAKE_FAIL:-}" && "$*" == *"$FAKE_FAIL"* ]]; then
  exit 1
fi
case "$1 $2" in
  "api repos/"*"/issues?"*) echo "${FAKE_OPEN_ISSUE:-}" ;;
  "run list") echo "${FAKE_LAST_GREEN:-}" ;;
esac
exit 0
FAKE
chmod +x "$WORK/bin/gh"

SHA=1234567890abcdef1234567890abcdef12345678
GREEN=abcdef0123456789abcdef0123456789abcdef01
RUN=https://github.com/o/r/actions/runs/1

passed=0
failed=0

# check <expected exit> <description> <grep patterns the log must match, `!` negates> -- <env>
check() {
  local expected="$1" description="$2"
  shift 2
  local patterns=()
  while [[ "$1" != "--" ]]; do
    patterns+=("$1")
    shift
  done
  shift
  local log="$WORK/log" output actual
  : > "$log"
  output=$(env -i PATH="$WORK/bin:$PATH" FAKE_LOG="$log" \
    BUILD_RESULT=failure BUILD_SHA="$SHA" RUN_URL="$RUN" GH_REPO=o/r \
    "$@" bash "$NOTIFY" 2>&1)
  actual=$?
  local ok=1
  [[ "$actual" == "$expected" ]] || ok=0
  local p
  for p in ${patterns[@]+"${patterns[@]}"}; do
    if [[ "$p" == "!"* ]]; then
      if grep -qE -- "${p:1}" "$log"; then ok=0; fi
    else
      if ! grep -qE -- "$p" "$log"; then ok=0; fi
    fi
  done
  if [[ "$ok" == 1 ]]; then
    passed=$((passed + 1))
  else
    failed=$((failed + 1))
    echo "FAIL: $description (expected exit $expected, got $actual)"
    while IFS= read -r line; do echo "    out: $line"; done <<< "$output"
    sed 's/^/    gh: /' "$log"
  fi
}

# failure.
check 0 "failure, no issue: label and issue created, with comparison" \
  "^label create develop-build --force" \
  "^issue create --title Develop build en rojo --label develop-build" \
  "1234567" "$RUN" "compare/abcdef0\.\.\.1234567" \
  "!issue comment" \
  -- FAKE_LAST_GREEN="$GREEN"
check 0 "failure, open issue: comment only" \
  "^issue comment 42 --body Sigue en rojo en 1234567" "compare/abcdef0\.\.\.1234567" \
  "!issue create" "!label create" "!issue close" \
  -- FAKE_OPEN_ISSUE=42 FAKE_LAST_GREEN="$GREEN"
check 0 "failure, no green build yet: no comparison" \
  "^issue create" "!compare/" \
  -- FAKE_LAST_GREEN=
check 0 "failure, last green is this commit: no comparison" \
  "^issue create" "!compare/" \
  -- FAKE_LAST_GREEN="$SHA"

# success.
check 0 "success, open issue: comment and close" \
  "^issue comment 42 --body Vuelve a verde en 1234567: $RUN" "^issue close 42" \
  "!issue create" "!run list" \
  -- BUILD_RESULT=success FAKE_OPEN_ISSUE=42
check 0 "success, no issue: nothing" \
  "^api repos/o/r/issues\?labels=develop-build&state=open&per_page=100 --jq " \
  "!issue (create|comment|close)" "!^label" \
  -- BUILD_RESULT=success

# No notice at all: gh is never called.
for result in cancelled skipped; do
  check 0 "result '${result:-empty}': no gh call" "!." -- BUILD_RESULT="$result" FAKE_OPEN_ISSUE=42
done

# A failing gh call fails the script.
check 1 "issue lookup fails" "!issue create" -- FAKE_FAIL="/issues?"
check 1 "run list fails" "!issue create" -- FAKE_FAIL="run list"
check 1 "issue create fails" -- FAKE_FAIL="issue create"
check 1 "issue close fails" -- BUILD_RESULT=success FAKE_OPEN_ISSUE=42 FAKE_FAIL="issue close"

# Missing inputs.
check 1 "no sha" "!." -- BUILD_SHA=
check 1 "no result" "!." -- BUILD_RESULT=

echo "develop-build-notify-test: $passed passed, $failed failed"
[[ "$failed" -eq 0 ]]
