#!/usr/bin/env bash
# Keeps one issue open while the full build of develop (develop-build.yml) is red.
#
# Inputs (environment):
#   BUILD_RESULT   result of the build-macos job: success, failure, cancelled or skipped
#   BUILD_SHA      commit that was built
#   RUN_URL        link to this workflow run
#   GH_REPO        owner/repo, read by gh
#   GH_TOKEN       token with issues: write and actions: read, read by gh
#   SERVER_URL     optional, defaults to https://github.com
#
# Rules:
#   - failure: comment on the open issue labelled develop-build, or open one (creating the
#     label if it is missing). The text links the run and, when there is an earlier green
#     build, the comparison from it: merges that were queued and never built on their own
#     are in that range.
#   - success: if an issue is open, comment that develop is green again and close it.
#   - cancelled, skipped or anything else: no issue is touched. A cancelled job is a runner
#     that never came, a timeout or a manual cancel, not a broken build; the next build
#     settles it.
#
# Any gh call that fails fails the script, so a notice that could not be posted shows up as
# a red job.

set -euo pipefail

LABEL="develop-build"
TITLE="Develop build en rojo"
WORKFLOW="develop-build.yml"

: "${BUILD_RESULT:?}" "${BUILD_SHA:?}" "${RUN_URL:?}" "${GH_REPO:?}"
SERVER_URL="${SERVER_URL:-https://github.com}"
short_sha="${BUILD_SHA:0:7}"

summary() {
  echo "$1"
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    echo "$1" >> "$GITHUB_STEP_SUMMARY"
  fi
}

# The REST list of issues, not `gh issue list --label`: that one goes through the search API,
# whose index can lag behind an issue opened moments ago. The list also returns pull requests,
# which are left out.
open_issue() {
  gh api "repos/$GH_REPO/issues?labels=$LABEL&state=open&per_page=100" \
    --jq '[.[] | select(.pull_request == null)][0].number // empty'
}

# Comparison from the last green build of develop to this commit, or nothing.
compare_line() {
  local last_green
  # `|| return 1`: errexit does not reach a function that runs inside $(...).
  last_green=$(gh run list --workflow "$WORKFLOW" --branch develop --status success --limit 1 \
    --json headSha --jq '.[0].headSha // empty') || return 1
  if [[ -n "$last_green" && "$last_green" != "$BUILD_SHA" ]]; then
    echo "- Cambios desde el último build verde: $SERVER_URL/$GH_REPO/compare/${last_green:0:7}...$short_sha"
  fi
}

# --force creates the label or updates it when it already exists: it never fails on a repeat.
ensure_label() {
  gh label create "$LABEL" --force --color B60205 --description "El build completo de develop está en rojo"
}

case "$BUILD_RESULT" in
  failure)
    issue=$(open_issue)
    compare=$(compare_line)
    if [[ -n "$issue" ]]; then
      body="Sigue en rojo en $short_sha.

- Ejecución: $RUN_URL
${compare}"
      gh issue comment "$issue" --body "$body"
      summary "Build en rojo: comentado en la issue #$issue."
    else
      ensure_label
      body="El build completo de \`develop\` falla en $short_sha.

- Ejecución: $RUN_URL
${compare}"
      gh issue create --title "$TITLE" --label "$LABEL" --body "$body"
      summary "Build en rojo: abierta una issue."
    fi
    ;;
  success)
    issue=$(open_issue)
    if [[ -n "$issue" ]]; then
      gh issue comment "$issue" --body "Vuelve a verde en $short_sha: $RUN_URL"
      gh issue close "$issue"
      summary "Build en verde: cerrada la issue #$issue."
    else
      summary "Build en verde: no hay issue abierta."
    fi
    ;;
  *)
    summary "Build con resultado '$BUILD_RESULT': no se avisa."
    ;;
esac
