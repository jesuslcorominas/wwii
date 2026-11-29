#!/usr/bin/env bash
# Table test for ci-gate.sh. Runs in the CI Gate job before the real decision, and locally:
#   bash .github/scripts/ci-gate-test.sh
#
# Each case: expected exit code, a description and the environment for ci-gate.sh. The
# environment starts from an all-green PR that needs every build; a case overrides keys.

set -u

GATE="$(dirname "$0")/ci-gate.sh"
passed=0
failed=0

check() {
  local expected="$1" description="$2"
  shift 2
  local actual output
  output=$(env -i PATH="$PATH" \
    SCOPE_RESULT=success NEEDS_IOS_BUILD=true NEEDS_FULL_BUILD=true \
    LINT_RESULT=success TESTS_RESULT=success BUILD_APPS_RESULT=success \
    IOS_RESULT=success MACOS_RESULT=success \
    "$@" bash "$GATE" 2>&1)
  actual=$?
  if [[ "$actual" == "$expected" ]]; then
    passed=$((passed + 1))
  else
    failed=$((failed + 1))
    echo "FAIL: $description (expected exit $expected, got $actual)"
    echo "$output" | sed 's/^/    /'
  fi
}

# Passing gates.
check 0 "everything green"
check 0 "docs-only PR: both macOS builds skipped on purpose" \
  NEEDS_IOS_BUILD=false NEEDS_FULL_BUILD=false IOS_RESULT=skipped MACOS_RESULT=skipped
check 0 "launcher-only PR: iOS skipped on purpose, full build ran" \
  NEEDS_IOS_BUILD=false IOS_RESULT=skipped
check 0 "full build failed: warns, does not block" MACOS_RESULT=failure
check 0 "full build cancelled: warns, does not block" MACOS_RESULT=cancelled

# scope.
for result in failure cancelled skipped; do
  check 1 "scope $result, builds skipped" \
    SCOPE_RESULT=$result NEEDS_IOS_BUILD= NEEDS_FULL_BUILD= IOS_RESULT=skipped MACOS_RESULT=skipped
done
check 1 "scope failed although every other job passed" SCOPE_RESULT=failure
check 1 "scope with no result" SCOPE_RESULT=
check 1 "scope failed even if its outputs said skip" \
  SCOPE_RESULT=failure NEEDS_IOS_BUILD=false NEEDS_FULL_BUILD=false IOS_RESULT=skipped MACOS_RESULT=skipped

# Jobs that must always succeed.
for job in LINT_RESULT TESTS_RESULT BUILD_APPS_RESULT; do
  for result in failure cancelled skipped ""; do
    check 1 "$job=${result:-empty}" "$job=$result"
  done
done

# iOS.
for result in failure cancelled; do
  check 1 "iOS $result" IOS_RESULT=$result
done
check 1 "iOS skipped although scope asked for it" IOS_RESULT=skipped
check 1 "iOS skipped with no scope output" NEEDS_IOS_BUILD= IOS_RESULT=skipped
check 1 "iOS with no result" IOS_RESULT=

# Full build (macOS).
check 1 "full build skipped although scope asked for it" MACOS_RESULT=skipped
check 1 "full build skipped with no scope output" NEEDS_FULL_BUILD= MACOS_RESULT=skipped
check 1 "full build with no result" MACOS_RESULT=

echo "ci-gate-test: $passed passed, $failed failed"
[[ "$failed" -eq 0 ]]
