#!/usr/bin/env bash
# Posts the verdict of the advisory PR-Agent review (pr-agent.yml) as a COMMENT review, so a
# review without findings is visible too. It never approves nor requests changes: the approval
# that counts is the one of the required reviewer, and CI Gate stays the only gate.
#
# Inputs (environment):
#   REVIEW_JSON    the `review` output of the PR-Agent step: the JSON of the review of this run,
#                  already filtered by min_finding_confidence. Empty when there was no review.
#   AGENT_OUTCOME  outcome of the PR-Agent step: success, failure, cancelled or skipped
#   EVENT_NAME     pull_request or issue_comment
#   COMMENT_BODY   body of the comment that ran the command (issue_comment only)
#   PR_NUMBER      pull request number
#   HEAD_SHA       head commit the review ran on
#   GH_REPO        owner/repo, read by gh
#   GH_TOKEN       token with pull-requests: write, read by gh
#
# Rules:
#   - A review was asked for when the event is pull_request (automatic review) or the comment
#     starts with /review or /improve (the same review since PR-Agent 0.51).
#   - success with a JSON object: verdict from its findings. Each item of key_issues_to_review
#     is one finding, and so is a security_concerns that is not a "no" by the rule of PR-Agent
#     (is_value_no in pr_agent/algo/utils.py): empty or false, or "no", "none" or "false" once
#     trimmed and lowercased. "No." is not a "no" there, so it counts here too. The severity
#     is the first P0, P1 or P2 in issue_header, else in issue_content; the verdict names the
#     highest one, or none if no finding carries it.
#   - success without output: nothing (a command that does not review, such as /ask, or a
#     review PR-Agent skipped).
#   - success with an output that is not a JSON object, or failure: "sin resultado" when a
#     review was asked for, nothing otherwise.
#   - cancelled, skipped or anything else: nothing.
#   - Before posting, the earlier verdicts of the bot on this PR are listed; after posting, each
#     one is edited into a single line that points to the new one. A posted review cannot be
#     deleted, so only the newest verdict stays in force.
#
# Any gh call that fails fails the script.

set -euo pipefail

BOT_LOGIN="github-actions[bot]"
MARKER="<!-- pr-agent-verdict sha="

for name in AGENT_OUTCOME PR_NUMBER HEAD_SHA GH_REPO; do
  if [[ -z "${!name:-}" ]]; then
    echo "::error::$name is not set" >&2
    exit 1
  fi
done
if [[ ! "$PR_NUMBER" =~ ^[0-9]+$ ]]; then
  echo "::error::PR_NUMBER is not a number" >&2
  exit 1
fi
if [[ ! "$HEAD_SHA" =~ ^[0-9a-f]{40}$ ]]; then
  echo "::error::HEAD_SHA is not a full commit sha" >&2
  exit 1
fi

REVIEW_JSON="${REVIEW_JSON:-}"
EVENT_NAME="${EVENT_NAME:-}"
COMMENT_BODY="${COMMENT_BODY:-}"

requested=false
if [[ "$EVENT_NAME" == "pull_request" ]]; then
  requested=true
else
  command_word="${COMMENT_BODY%%[[:space:]]*}"
  case "$command_word" in
    /review | /improve) requested=true ;;
  esac
fi

# Prints "<findings> <highest severity digit or empty>" for a JSON object, fails otherwise.
summarize() {
  jq -er '
    # is_value_no of PR-Agent 0.51: a falsy value, or "no", "none" or "false" once trimmed and
    # lowercased.
    def is_no:
      if . == null or . == false or . == "" or . == 0 or . == [] or . == {} then true
      else (tostring | gsub("^\\s+|\\s+$"; "") | ascii_downcase) as $v
        | $v == "no" or $v == "none" or $v == "false"
      end;
    def severity:
      [(.issue_header // "" | tostring), (.issue_content // "" | tostring)]
      | map([match("\\bP([0-2])\\b").captures[0].string] | first)
      | map(select(. != null))
      | first;
    if type != "object" or length == 0 then error("not a review") else . end
    | (.key_issues_to_review // [] | if type == "array" then map(select(type == "object")) else [] end)
        as $issues
      | (.security_concerns | is_no) as $no_security
      | ([$issues[] | severity] | map(select(. != null)) | min) as $highest
      | ($issues | length) + (if $no_security then 0 else 1 end)
      | "\(.) \($highest // "")"
  ' <<< "$1"
}

verdict=""
case "$AGENT_OUTCOME" in
  success)
    if [[ -z "$REVIEW_JSON" ]]; then
      echo "PR-Agent left no review output: no verdict."
      exit 0
    fi
    if summary=$(summarize "$REVIEW_JSON" 2> /dev/null); then
      read -r findings highest <<< "$summary"
      highest="${highest:-}"
      if [[ "$findings" -eq 0 ]]; then
        verdict="✅ Revisión automática: aprobación recomendada"
      else
        noun="hallazgos"
        [[ "$findings" -eq 1 ]] && noun="hallazgo"
        detail="$findings $noun"
        [[ -n "$highest" ]] && detail="$detail, el más grave P$highest"
        verdict="⚠️ Revisión automática: cambios recomendados ($detail)"
      fi
    elif [[ "$requested" == true ]]; then
      verdict="⚪ Revisión automática: sin resultado"
    else
      echo "Unreadable output from a command that does not review: no verdict."
      exit 0
    fi
    ;;
  failure)
    if [[ "$requested" != true ]]; then
      echo "PR-Agent failed on a command that does not review: no verdict."
      exit 0
    fi
    verdict="⚪ Revisión automática: sin resultado"
    ;;
  *)
    echo "PR-Agent outcome '$AGENT_OUTCOME': no verdict."
    exit 0
    ;;
esac

short="${HEAD_SHA:0:7}"
body="**$verdict**

Revisado en \`$short\`.

_Revisión consultiva de PR-Agent: no sustituye a la revisión obligatoria ni a CI Gate._

$MARKER$HEAD_SHA -->"

# Earlier verdicts still in force: "<review id> <sha>" per line.
earlier=$(gh api --paginate "repos/$GH_REPO/pulls/$PR_NUMBER/reviews" --jq "
  .[]
  | select(.user.login == \"$BOT_LOGIN\")
  | (.body // \"\") as \$body
  | select(\$body | contains(\"$MARKER\"))
  | (try (\$body | capture(\"$MARKER(?<sha>[0-9a-f]{40}) -->\").sha) catch null) as \$sha
  | select(\$sha != null)
  | \"\(.id) \(\$sha)\"
")

gh api -X POST "repos/$GH_REPO/pulls/$PR_NUMBER/reviews" \
  -f commit_id="$HEAD_SHA" -f event=COMMENT -f body="$body" > /dev/null
echo "Posted: $verdict ($short)"

while read -r review_id old_sha; do
  [[ -z "$review_id" ]] && continue
  old_body="~~Veredicto de la revisión automática sobre \`${old_sha:0:7}\`~~: sustituido por el de \`$short\`.

<!-- pr-agent-verdict-superseded sha=$old_sha -->"
  gh api -X PUT "repos/$GH_REPO/pulls/$PR_NUMBER/reviews/$review_id" -f body="$old_body" > /dev/null
  echo "Superseded review $review_id (${old_sha:0:7})"
done <<< "$earlier"
