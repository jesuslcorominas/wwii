#!/usr/bin/env bash
# Decides the CI Gate of pr-checks.yml from the results of the jobs it needs.
#
# Inputs (environment, filled from the `needs` context):
#   SCOPE_RESULT       result of `scope`
#   NEEDS_IOS_BUILD    `scope` output: "true" when the PR needs ios-build
#   NEEDS_FULL_BUILD   `scope` output: "true" when the PR needs build-macos
#   LINT_RESULT, TESTS_RESULT, BUILD_APPS_RESULT, IOS_RESULT, MACOS_RESULT
#
# Rules:
#   - scope, lint, test-and-coverage and build-apps must succeed. Anything else fails,
#     `skipped` included: none of them is ever skipped on purpose.
#   - ios-build must succeed, or be skipped because scope succeeded and asked to skip it.
#   - build-macos does not block when it runs, but a skip scope did not ask for fails:
#     it means the build that should have run never did.
#
# Exit 0 when the gate passes, 1 when it fails. Prints one line per job.

set -u

failed=0

fail() {
  echo "❌ $1"
  failed=1
}

require_success() {
  local name="$1" result="$2"
  if [[ "$result" == "success" ]]; then
    echo "✅ $name: success"
  else
    fail "$name: ${result:-missing} (must be success)"
  fi
}

require_success "Detect change scope" "${SCOPE_RESULT:-}"
require_success "Lint (ktlint)" "${LINT_RESULT:-}"
require_success "Tests & Coverage" "${TESTS_RESULT:-}"
require_success "Build apps (Linux)" "${BUILD_APPS_RESULT:-}"

scope_ok=false
[[ "${SCOPE_RESULT:-}" == "success" ]] && scope_ok=true

ios="${IOS_RESULT:-}"
if [[ "$ios" == "success" ]]; then
  echo "✅ iOS build (simulator): success"
elif [[ "$ios" == "skipped" && "$scope_ok" == "true" && "${NEEDS_IOS_BUILD:-}" == "false" ]]; then
  echo "⏩ iOS build (simulator): skipped, the PR does not touch code built for iOS"
else
  fail "iOS build (simulator): ${ios:-missing} (scope: ${SCOPE_RESULT:-missing}, needs_ios_build: ${NEEDS_IOS_BUILD:-missing})"
fi

macos="${MACOS_RESULT:-}"
if [[ "$macos" == "success" ]]; then
  echo "✅ Full build (macOS): success"
elif [[ "$macos" == "skipped" ]]; then
  if [[ "$scope_ok" == "true" && "${NEEDS_FULL_BUILD:-}" == "false" ]]; then
    echo "⏩ Full build (macOS): skipped, the PR does not touch the app build"
  else
    fail "Full build (macOS): skipped without scope asking for it (scope: ${SCOPE_RESULT:-missing}, needs_full_build: ${NEEDS_FULL_BUILD:-missing})"
  fi
elif [[ "$macos" == "failure" ]]; then
  echo "⚠️ Full build (macOS): failure, not blocking yet, but ./gradlew build is broken"
elif [[ "$macos" == "cancelled" ]]; then
  echo "⚠️ Full build (macOS): cancelled, most likely it hit its timeout"
else
  fail "Full build (macOS): unexpected result '${macos:-missing}'"
fi

if [[ "$failed" -ne 0 ]]; then
  echo "CI Gate failed"
  exit 1
fi
echo "CI Gate passed"
