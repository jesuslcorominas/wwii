#!/usr/bin/env bash
# Table test for play-release.sh. Runs in CI Gate (pr-checks.yml) and locally:
#   bash .github/scripts/play-release-test.sh
#
# Two parts:
#   - the decision functions, sourced and called with sample JSON;
#   - the subcommands end to end, against a fake curl and a throwaway RSA key, so the
#     order of the calls (and which edits are committed) is checked without touching Play.
#
# The fake curl logs "METHOD URL [BODY]" per call and answers from the environment:
#   FAKE_BUNDLES   body of GET .../bundles
#   FAKE_BETA      body of GET .../tracks/beta
#   FAKE_FAIL      curl fails with an API error when "METHOD URL" contains this text

set -u

SCRIPT="$(cd "$(dirname "$0")" && pwd)/play-release.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

passed=0
failed=0

pass() { passed=$((passed + 1)); }
fail() {
  failed=$((failed + 1))
  echo "FAIL: $1" >&2
  local line
  if [[ -n "${2:-}" ]]; then
    while IFS= read -r line; do echo "  | $line"; done <<<"$2" >&2
  fi
}

# expect <description> <expected> <actual>
expect() {
  if [[ "$2" == "$3" ]]; then pass; else fail "$1" "expected: $2"$'\n'"actual:   $3"; fi
}

# ─── Decision functions ──────────────────────────────────────────────────────────────────

(
  # shellcheck source=/dev/null
  source "$SCRIPT"
  set +e
  bundles='{"bundles":[{"versionCode":3},{"versionCode":4}]}'
  expect "bundle present" true "$(bundle_has_code "$bundles" 4)"
  expect "bundle absent" false "$(bundle_has_code "$bundles" 5)"
  expect "bundle prefix is not a match" false "$(bundle_has_code '{"bundles":[{"versionCode":41}]}' 4)"
  expect "no bundles at all" false "$(bundle_has_code '{}' 1)"

  expect "next code: free code is kept" 6 "$(next_free_code "$bundles" 6)"
  expect "next code: taken code goes above Play" 5 "$(next_free_code "$bundles" 4)"
  expect "next code: above the highest, not +1" 8 "$(next_free_code '{"bundles":[{"versionCode":5},{"versionCode":7}]}' 5)"
  expect "next code: empty Play" 1 "$(next_free_code '{}' 1)"

  beta='{"track":"beta","releases":[{"status":"completed","versionCodes":["5"]}]}'
  expect "code in beta" true "$(track_has_code "$beta" 5)"
  expect "code not in beta" false "$(track_has_code "$beta" 6)"
  expect "empty track" false "$(track_has_code '{"track":"beta"}' 5)"

  expect "fraction empty means 1" 1 "$(rollout_fraction '')"
  expect "fraction 1" 1 "$(rollout_fraction 1)"
  expect "fraction 0.2" 0.2 "$(rollout_fraction 0.2)"
  for bad in 0 0.0 1.5 2 -0.5 abc '0,5' ' 0.5'; do
    if rollout_fraction "$bad" > /dev/null 2>&1; then fail "fraction '$bad' must be rejected"; else pass; fi
  done

  body=$(production_body 5 1 "Novedades")
  expect "completed status" completed "$(jq -r '.releases[0].status' <<<"$body")"
  expect "completed has no fraction" null "$(jq -r '.releases[0].userFraction' <<<"$body")"
  expect "track production" production "$(jq -r '.track' <<<"$body")"
  expect "version code" 5 "$(jq -r '.releases[0].versionCodes[0]' <<<"$body")"
  expect "notes language" es-ES "$(jq -r '.releases[0].releaseNotes[0].language' <<<"$body")"
  expect "notes text" Novedades "$(jq -r '.releases[0].releaseNotes[0].text' <<<"$body")"
  body=$(production_body 5 0.2 "Novedades")
  expect "staged status" inProgress "$(jq -r '.releases[0].status' <<<"$body")"
  expect "staged fraction" 0.2 "$(jq -r '.releases[0].userFraction' <<<"$body")"

  expect "api error message" "Version code 5 has already been used." \
    "$(api_error '{"error":{"code":403,"message":"Version code 5 has already been used."}}')"
  expect "no api error" "" "$(api_error '{"id":"e1"}')"
  expect "empty response is no error" "" "$(api_error '')"
  echo "$passed $failed" > "$WORK/unit"
)
read -r unit_passed unit_failed < "$WORK/unit" || { unit_passed=0; unit_failed=1; }
passed=$((passed + unit_passed))
failed=$((failed + unit_failed))

# ─── Subcommands against a fake curl ─────────────────────────────────────────────────────

mkdir "$WORK/bin"
cat > "$WORK/bin/curl" <<'FAKE'
#!/usr/bin/env bash
method=GET body="" url=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    -X) method="$2"; shift 2 ;;
    --data-binary) body="$2"; shift 2 ;;
    -H | -d) shift 2 ;;
    -*) shift ;;
    *) url="$1"; shift ;;
  esac
done
echo "$method $url $body" >> "$FAKE_LOG"
if [[ -n "${FAKE_FAIL:-}" && "$method $url" == *"$FAKE_FAIL"* ]]; then
  echo '{"error":{"code":400,"message":"fake failure"}}'
  exit 22
fi
case "$method $url" in
  "POST https://token.test"*) echo '{"access_token":"tok"}' ;;
  *"/edits/e1:commit") echo '{"id":"e1"}' ;;
  "POST "*"/edits") echo '{"id":"e1"}' ;;
  "GET "*"/bundles") echo "${FAKE_BUNDLES:-"{}"}" ;;
  "GET "*"/tracks/beta") echo "${FAKE_BETA:-"{}"}" ;;
  "PUT "*"/tracks/production") echo '{"track":"production"}' ;;
  "DELETE "*) echo '' ;;
  *) echo '{}' ;;
esac
FAKE
chmod +x "$WORK/bin/curl"

openssl genrsa -out "$WORK/key.pem" 2048 2> /dev/null
SERVICE_ACCOUNT=$(jq -n --rawfile key "$WORK/key.pem" '{client_email: "ci@test.iam", private_key: $key}')
printf 'Novedades de prueba\n' > "$WORK/notes"

# run <description> <expected exit> <expected stdout or -> <log patterns, ! negates> -- <env>
run() {
  local description="$1" expected="$2" expected_out="$3"
  shift 3
  local patterns=()
  while [[ "$1" != "--" ]]; do
    patterns+=("$1")
    shift
  done
  shift
  local log="$WORK/log" out actual ok=1 p
  : > "$log"
  out=$(env -i PATH="$WORK/bin:$PATH" FAKE_LOG="$log" PACKAGE_NAME=com.test.app \
    PLAY_API_URL=https://api.test/apps PLAY_TOKEN_URL=https://token.test/token \
    GOOGLE_PLAY_SERVICE_ACCOUNT_JSON="$SERVICE_ACCOUNT" NOTES_FILE="$WORK/notes" \
    "$@" 2> "$WORK/err")
  actual=$?
  [[ "$actual" == "$expected" ]] || ok=0
  [[ "$expected_out" == "-" || "$out" == "$expected_out" ]] || ok=0
  for p in ${patterns[@]+"${patterns[@]}"}; do
    if [[ "$p" == "!"* ]]; then
      if grep -qE -- "${p:1}" "$log"; then ok=0; fi
    elif ! grep -qE -- "$p" "$log"; then
      ok=0
    fi
  done
  if [[ "$ok" == 1 ]]; then pass; else
    fail "$description (exit $actual, want $expected)" "stdout: $out"$'\n'"stderr: $(cat "$WORK/err")"$'\n'"log:"$'\n'"$(cat "$log")"
  fi
}

BUNDLES='{"bundles":[{"versionCode":4},{"versionCode":5}]}'
BETA5='{"track":"beta","releases":[{"status":"completed","versionCodes":["5"]}]}'

run "bundle-exists: code taken" 0 true \
  "^POST https://token.test" "^GET .*/edits/e1/bundles" "^DELETE .*/edits/e1" "!:commit" -- \
  FAKE_BUNDLES="$BUNDLES" bash "$SCRIPT" bundle-exists 5
run "bundle-exists: code free" 0 false "!:commit" -- \
  FAKE_BUNDLES="$BUNDLES" bash "$SCRIPT" bundle-exists 6
run "bundle-exists: API error fails the run" 1 - "!:commit" -- \
  FAKE_FAIL="/bundles" bash "$SCRIPT" bundle-exists 6
run "bundle-exists: bad code" 1 - -- \
  bash "$SCRIPT" bundle-exists abc
run "next-code: taken code" 0 6 "^DELETE .*/edits/e1" "!:commit" -- \
  FAKE_BUNDLES="$BUNDLES" bash "$SCRIPT" next-code 4
run "next-code: free code" 0 6 "!:commit" -- \
  FAKE_BUNDLES="$BUNDLES" bash "$SCRIPT" next-code 6
run "next-code: API error fails the run" 1 - -- \
  FAKE_FAIL="/bundles" bash "$SCRIPT" next-code 6
run "next-code: a failed DELETE does not fail the run" 0 6 "^DELETE " -- \
  FAKE_BUNDLES="$BUNDLES" FAKE_FAIL="DELETE" bash "$SCRIPT" next-code 4
run "promote: not in beta and failed DELETE still says why" 1 - "!:commit" -- \
  FAKE_BETA="$BETA5" FAKE_FAIL="DELETE" bash "$SCRIPT" promote 6
run "track-has: code in beta" 0 true "^GET .*/tracks/beta" "^DELETE " -- \
  FAKE_BETA="$BETA5" bash "$SCRIPT" track-has beta 5

run "promote: full rollout" 0 - \
  "^PUT .*/tracks/production .*\"status\":\"completed\"" "^POST .*/edits/e1:commit" "!userFraction" -- \
  FAKE_BETA="$BETA5" bash "$SCRIPT" promote 5
run "promote: staged rollout" 0 - \
  "^PUT .*/tracks/production .*\"status\":\"inProgress\"" "\"userFraction\":0.2" "^POST .*:commit" -- \
  FAKE_BETA="$BETA5" PLAY_ROLLOUT_FRACTION=0.2 bash "$SCRIPT" promote 5
run "promote: notes are sent" 0 - "Novedades de prueba" -- \
  FAKE_BETA="$BETA5" bash "$SCRIPT" promote 5
run "promote: code not in beta, nothing committed" 1 - \
  "^GET .*/tracks/beta" "^DELETE .*/edits/e1" "!/tracks/production" "!:commit" -- \
  FAKE_BETA="$BETA5" bash "$SCRIPT" promote 6
run "promote: bad fraction never reaches Play" 1 - "!." -- \
  FAKE_BETA="$BETA5" PLAY_ROLLOUT_FRACTION=1.5 bash "$SCRIPT" promote 5
run "promote: zero fraction never reaches Play" 1 - "!." -- \
  FAKE_BETA="$BETA5" PLAY_ROLLOUT_FRACTION=0 bash "$SCRIPT" promote 5
run "promote: PUT error, nothing committed" 1 - "!:commit" -- \
  FAKE_BETA="$BETA5" FAKE_FAIL="/tracks/production" bash "$SCRIPT" promote 5
run "promote: missing service account" 1 - "!." -- \
  FAKE_BETA="$BETA5" GOOGLE_PLAY_SERVICE_ACCOUNT_JSON= bash "$SCRIPT" promote 5
run "promote: missing notes" 1 - "!:commit" -- \
  FAKE_BETA="$BETA5" NOTES_FILE="$WORK/none" bash "$SCRIPT" promote 5
run "unknown command" 1 - -- \
  bash "$SCRIPT" publish 5

echo "play-release: $passed passed, $failed failed"
[[ "$failed" == 0 ]]
