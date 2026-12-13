#!/usr/bin/env bash
# Table test for pr-agent-verdict.sh with a fake gh. Runs in CI Gate (pr-checks.yml) and
# locally:
#   bash .github/scripts/pr-agent-verdict-test.sh
#
# The fake gh logs every call on one line (newlines in arguments shown as \n) and answers
# from the environment:
#   FAKE_REVIEWS  JSON array of the PR reviews; a call with --jq runs the filter on it with jq
#   FAKE_FAIL     `gh` fails when its arguments contain this text

set -u

VERDICT="$(cd "$(dirname "$0")" && pwd)/pr-agent-verdict.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

mkdir "$WORK/bin"
cat > "$WORK/bin/gh" <<'FAKE'
#!/usr/bin/env bash
line="$*"
echo "${line//$'\n'/\\n}" >> "$FAKE_LOG"
if [[ -n "${FAKE_FAIL:-}" && "$*" == *"$FAKE_FAIL"* ]]; then
  exit 1
fi
while [[ $# -gt 0 ]]; do
  if [[ "$1" == "--jq" ]]; then
    jq -r "$2" <<< "${FAKE_REVIEWS:-[]}"
    exit $?
  fi
  shift
done
exit 0
FAKE
chmod +x "$WORK/bin/gh"

SHA=1234567890abcdef1234567890abcdef12345678
OLD=abcdef0123456789abcdef0123456789abcdef01
OLDER=0000000123456789abcdef0123456789abcdef01
POST="^api -X POST repos/o/r/pulls/7/reviews -f commit_id=$SHA -f event=COMMENT -f body="

passed=0
failed=0

# check <expected exit> <description> <grep patterns the log must match, `!` negates> -- <env>
# Every case also checks that no review other than COMMENT is ever sent.
check() {
  local expected="$1" description="$2"
  shift 2
  local patterns=("!event=(APPROVE|REQUEST_CHANGES)")
  while [[ "$1" != "--" ]]; do
    patterns+=("$1")
    shift
  done
  shift
  local log="$WORK/log" output actual
  : > "$log"
  output=$(env -i PATH="$WORK/bin:$PATH" FAKE_LOG="$log" \
    AGENT_OUTCOME=success EVENT_NAME=pull_request PR_NUMBER=7 HEAD_SHA="$SHA" GH_REPO=o/r \
    "$@" bash "$VERDICT" 2>&1)
  actual=$?
  local ok=1
  [[ "$actual" == "$expected" ]] || ok=0
  local p
  for p in "${patterns[@]}"; do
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

issue() { # issue <header> [content]
  jq -cn --arg h "$1" --arg c "${2:-Descripción.}" \
    '{relevant_file: "a.kt", issue_header: $h, issue_content: $c, start_line: 1, end_line: 2}'
}
review() { # review <security_concerns> <issue json>...
  local security="$1"
  shift
  jq -cn --arg s "$security" '{security_concerns: $s, key_issues_to_review: $ARGS.positional}' \
    --jsonargs "$@"
}

CLEAN=$(review "No")
NOTE="Revisado en .1234567.\.\\\\n\\\\n_Revisión consultiva de PR-Agent: no sustituye a la revisión obligatoria ni a CI Gate._"

# Verdicts from the review output.
check 0 "no findings: approval recommended" \
  "${POST}\*\*✅ Revisión automática: aprobación recomendada\*\*" "$NOTE" \
  "<!-- pr-agent-verdict sha=$SHA -->" "!-X PUT" \
  -- REVIEW_JSON="$CLEAN"
check 0 "no key_issues_to_review key: approval recommended" \
  "${POST}\*\*✅ Revisión automática: aprobación recomendada" \
  -- REVIEW_JSON='{"security_concerns":"No","estimated_effort_to_review_[1-5]":"2"}'
for level in 0 1 2; do
  check 0 "one P$level finding" \
    "${POST}\*\*⚠️ Revisión automática: cambios recomendados \(1 hallazgo, el más grave P$level\)\*\*" \
    -- REVIEW_JSON="$(review "No" "$(issue "P$level: Algo")")"
done
check 0 "mixed severities: the highest one" \
  "cambios recomendados \(3 hallazgos, el más grave P1\)" \
  -- REVIEW_JSON="$(review "No" "$(issue "P2: Uno")" "$(issue "Dos" "P1: en el contenido.")" "$(issue "Tres")")"
check 0 "severity in the header wins over the content" \
  "cambios recomendados \(1 hallazgo, el más grave P2\)" \
  -- REVIEW_JSON="$(review "No" "$(issue "P2: Uno" "Podría ser P0.")")"
check 0 "no severity: none invented" \
  "cambios recomendados \(2 hallazgos\)\*\*" "!el más grave" \
  -- REVIEW_JSON="$(review "No" "$(issue "Posible error")" "$(issue "Otro" "Sin severidad, ni AP1 ni P3.")")"
check 0 "security concern counts as a finding" \
  "cambios recomendados \(2 hallazgos, el más grave P2\)" \
  -- REVIEW_JSON="$(review "Exposición de secretos: el token se imprime." "$(issue "P2: Uno")")"
check 0 "security concern alone" \
  "cambios recomendados \(1 hallazgo\)\*\*" \
  -- REVIEW_JSON="$(review "Inyección: ...")"

# security_concerns follows is_value_no of PR-Agent 0.51: a falsy value, or "no", "none" or
# "false" once trimmed and lowercased, is no concern. "No." is not in that list, so it counts.
for no in "No" "no" " NO " "None" "none" "NONE" "False" "false" ""; do
  check 0 "security_concerns '$no': no concern" "${POST}\*\*✅" \
    -- REVIEW_JSON="$(review "$no")"
done
for no in 'null' 'false' '0' '[]' '{}'; do
  check 0 "security_concerns $no (JSON): no concern" "${POST}\*\*✅" \
    -- REVIEW_JSON="{\"security_concerns\":$no,\"key_issues_to_review\":[]}"
done
check 0 "security_concerns absent: no concern" "${POST}\*\*✅" \
  -- REVIEW_JSON='{"key_issues_to_review":[]}'
for concern in "No." "Ninguno" "true"; do
  check 0 "security_concerns '$concern': a concern, as in PR-Agent" \
    "cambios recomendados \(1 hallazgo\)\*\*" \
    -- REVIEW_JSON="$(review "$concern")"
done
check 0 "/review comment: verdict" "${POST}\*\*✅" \
  -- EVENT_NAME=issue_comment COMMENT_BODY="/review" REVIEW_JSON="$CLEAN"
check 0 "/improve comment: verdict" "${POST}\*\*✅" \
  -- EVENT_NAME=issue_comment COMMENT_BODY="/improve
algo más" REVIEW_JSON="$CLEAN"

# No result.
for bad in '{}' 'null' '[]' 'no es json' '"texto"'; do
  check 0 "requested review, output '$bad': sin resultado" \
    "${POST}\*\*⚪ Revisión automática: sin resultado\*\*" \
    -- REVIEW_JSON="$bad"
done
check 0 "PR-Agent fails on the automatic review: sin resultado" \
  "${POST}\*\*⚪ Revisión automática: sin resultado\*\*" \
  -- AGENT_OUTCOME=failure
check 0 "PR-Agent fails on /review: sin resultado" \
  "${POST}\*\*⚪ Revisión automática: sin resultado" \
  -- AGENT_OUTCOME=failure EVENT_NAME=issue_comment COMMENT_BODY="/review"
check 0 "failure outranks a partial output" "sin resultado" "!✅" \
  -- AGENT_OUTCOME=failure REVIEW_JSON="$CLEAN"

# Nothing posted: gh is never called.
check 0 "/ask without output: nothing" "!." \
  -- EVENT_NAME=issue_comment COMMENT_BODY="/ask ¿por qué?"
check 0 "/ask fails: nothing" "!." \
  -- AGENT_OUTCOME=failure EVENT_NAME=issue_comment COMMENT_BODY="/ask ¿por qué?"
check 0 "/ask with an unreadable output: nothing" "!." \
  -- EVENT_NAME=issue_comment COMMENT_BODY="/ask x" REVIEW_JSON='{}'
check 0 "/reviewer is not /review: nothing on failure" "!." \
  -- AGENT_OUTCOME=failure EVENT_NAME=issue_comment COMMENT_BODY="/reviewer"
check 0 "review skipped without output: nothing" "!." -- REVIEW_JSON=
for outcome in cancelled skipped; do
  check 0 "outcome $outcome: nothing" "!." -- AGENT_OUTCOME="$outcome" REVIEW_JSON="$CLEAN"
done

# Earlier verdicts are superseded, after the new one is posted.
REVIEWS=$(jq -cn --arg old "$OLD" --arg older "$OLDER" '[
  {id: 1, user: {login: "github-actions[bot]"}, body: ("**✅ x**\n\n<!-- pr-agent-verdict sha=" + $older + " -->")},
  {id: 2, user: {login: "github-actions[bot]"}, body: ""},
  {id: 3, user: {login: "github-actions[bot]"}, body: null},
  {id: 4, user: {login: "someone"}, body: ("<!-- pr-agent-verdict sha=" + $old + " -->")},
  {id: 5, user: {login: "github-actions[bot]"}, body: ("~~x~~\n\n<!-- pr-agent-verdict-superseded sha=" + $old + " -->")},
  {id: 6, user: {login: "github-actions[bot]"}, body: "<!-- pr-agent-verdict sha=zzz -->"},
  {id: 8, user: {login: "github-actions[bot]"}, body: ("**⚠️ y**\n\n<!-- pr-agent-verdict sha=" + $old + " -->")}
]')
check 0 "earlier verdicts of the bot superseded, others untouched" \
  "^api --paginate repos/o/r/pulls/7/reviews --jq" \
  "^api -X PUT repos/o/r/pulls/7/reviews/1 -f body=~~Veredicto de la revisión automática sobre .0000000.~~: sustituido por el de .1234567.\.\\\\n\\\\n<!-- pr-agent-verdict-superseded sha=$OLDER -->$" \
  "^api -X PUT repos/o/r/pulls/7/reviews/8 -f body=~~Veredicto de la revisión automática sobre .abcdef0.~~" \
  "!reviews/[234569] " \
  -- REVIEW_JSON="$CLEAN" FAKE_REVIEWS="$REVIEWS"
check 0 "the new verdict is posted before the old ones are edited" "${POST}" -- REVIEW_JSON="$CLEAN" FAKE_REVIEWS="$REVIEWS"
order=$(grep -nE -- "-X (POST|PUT)" "$WORK/log" | head -1)
if [[ "$order" == *"-X POST"* ]]; then
  passed=$((passed + 1))
else
  failed=$((failed + 1))
  echo "FAIL: first write is not the POST: $order"
fi
check 0 "sin resultado supersedes too" "sin resultado" "-X PUT repos/o/r/pulls/7/reviews/8 " \
  -- AGENT_OUTCOME=failure FAKE_REVIEWS="$REVIEWS"

# A failing gh call fails the script.
check 1 "review list fails: nothing posted" "!-X POST" -- REVIEW_JSON="$CLEAN" FAKE_FAIL="--paginate"
check 1 "post fails: nothing superseded" "!-X PUT" \
  -- REVIEW_JSON="$CLEAN" FAKE_REVIEWS="$REVIEWS" FAKE_FAIL="-X POST"
check 1 "supersede fails" -- REVIEW_JSON="$CLEAN" FAKE_REVIEWS="$REVIEWS" FAKE_FAIL="-X PUT"

# Missing or malformed inputs: gh is never called.
check 1 "no sha" "!." -- REVIEW_JSON="$CLEAN" HEAD_SHA=
check 1 "short sha" "!." -- REVIEW_JSON="$CLEAN" HEAD_SHA=1234567
check 1 "no PR number" "!." -- REVIEW_JSON="$CLEAN" PR_NUMBER=
check 1 "PR number not a number" "!." -- REVIEW_JSON="$CLEAN" PR_NUMBER="7;x"
check 1 "no outcome" "!." -- REVIEW_JSON="$CLEAN" AGENT_OUTCOME=
check 1 "no repo" "!." -- REVIEW_JSON="$CLEAN" GH_REPO=

echo "pr-agent-verdict-test: $passed passed, $failed failed"
[[ "$failed" -eq 0 ]]
