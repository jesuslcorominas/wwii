#!/usr/bin/env bash
# Decides the CI Gate of pr-checks.yml from the results of the jobs it needs.
#
# Inputs (environment, filled from the `needs` context):
#   SCOPE_RESULT       result of `scope`
#   NEEDS_IOS_BUILD    `scope` output: "true" when the PR needs ios-build
#   NEEDS_MAPGEN_TESTS `scope` output: "true" when the PR needs mapgen-tests
#   LINT_RESULT, TESTS_RESULT, BUILD_APPS_RESULT, IOS_RESULT, MAPGEN_RESULT
#
# Rules:
#   - scope, lint, test-and-coverage and build-apps must succeed. Anything else fails,
#     `cancelled` and `skipped` included: none of them is ever skipped on purpose.
#   - ios-build and mapgen-tests must succeed, or be skipped because scope succeeded and asked
#     to skip them. `cancelled` fails too (a runner that cancels it does not let the PR through).
#
# The full `./gradlew build` on macOS is not part of the gate: it runs after the merge,
# in develop-build.yml.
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

# A job that scope can skip: success, or skipped when scope succeeded and said it was not needed.
require_scoped() {
  local name="$1" result="$2" output="$3" needed="$4" why="$5"
  if [[ "$result" == "success" ]]; then
    echo "✅ $name: success"
  elif [[ "$result" == "skipped" && "$scope_ok" == "true" && "$needed" == "false" ]]; then
    echo "⏩ $name: skipped, $why"
  else
    fail "$name: ${result:-missing} (scope: ${SCOPE_RESULT:-missing}, $output: ${needed:-missing})"
  fi
}

require_scoped "iOS build (simulator)" "${IOS_RESULT:-}" needs_ios_build "${NEEDS_IOS_BUILD:-}" \
  "the PR does not touch code built for iOS"
require_scoped "Map generator tests" "${MAPGEN_RESULT:-}" needs_mapgen_tests "${NEEDS_MAPGEN_TESTS:-}" \
  "the PR does not touch tools/mapgen"

if [[ "$failed" -ne 0 ]]; then
  echo "CI Gate failed"
  exit 1
fi
echo "CI Gate passed"
