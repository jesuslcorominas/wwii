#!/usr/bin/env bash
# Talks to the Google Play Android Publisher API (v3) for the release flow:
#   publish-android.yml  asks `next-code` before uploading a bundle to the beta track
#   post-release.yml     runs `promote` when a release/** PR is merged into main
#
# Usage:
#   play-release.sh token                       prints an access token (masked in Actions)
#   play-release.sh bundle-exists <versionCode> prints true if Play already has that bundle
#   play-release.sh next-code <versionCode>     prints that code if it is free in Play, or the
#                                               first free one above every bundle in Play
#   play-release.sh track-has <track> <code>    prints true if the track has a release with it
#   play-release.sh promote <versionCode>       assigns that code, already in beta, to production
#
# Inputs (environment):
#   GOOGLE_PLAY_SERVICE_ACCOUNT_JSON  service account key (JSON) with release rights on the app
#   PACKAGE_NAME                      application id, e.g. com.jesuslcorominas.mesademando.wwii
#   PLAY_ROLLOUT_FRACTION             promote only: share of users, in (0, 1]; empty means 1
#   NOTES_FILE                        promote only: release notes, default
#                                     distribution/whatsnew/whatsnew-es-ES
#   PLAY_API_URL, PLAY_TOKEN_URL      optional, only to point the table test at a fake server
#
# The token is a JWT-bearer grant signed with openssl: the service account cannot be
# impersonated through IAM. Every edit that is only read is deleted; promote
# commits its edit only after checking that the code is in beta, and validates the fraction
# before calling Play at all.
#
# The decision functions (no network) can be sourced by play-release-test.sh.

set -euo pipefail
# Bash 4.4+ (the runner); older shells rely on the explicit checks after each call.
shopt -s inherit_errexit 2> /dev/null || true

PLAY_API_URL="${PLAY_API_URL:-https://androidpublisher.googleapis.com/androidpublisher/v3/applications}"
PLAY_TOKEN_URL="${PLAY_TOKEN_URL:-https://oauth2.googleapis.com/token}"
NOTES_LANGUAGE="es-ES"

# ─── Decisions (no network) ──────────────────────────────────────────────────────────────

# bundle_has_code <bundles json> <code>: true if the list of bundles of an edit has the code.
bundle_has_code() {
  jq -r --arg c "$2" '[.bundles[]?.versionCode | tostring] | if index($c) == null then "false" else "true" end' <<<"$1"
}

# next_free_code <bundles json> <code>: the code itself if Play does not have it yet; if it
# does, one more than the highest code in Play, so a single bump is always enough.
next_free_code() {
  jq -r --argjson c "$2" '[.bundles[]?.versionCode | tonumber] as $codes
    | if ($codes | index($c)) == null then $c else ([$codes[], $c] | max) + 1 end' <<<"$1"
}

# track_has_code <track json> <code>: true if any release of the track carries the code.
track_has_code() {
  jq -r --arg c "$2" '[.releases[]?.versionCodes[]? | tostring] | if index($c) == null then "false" else "true" end' <<<"$1"
}

# rollout_fraction <value>: prints the fraction to use (empty means 1), or fails if it is not
# a number in (0, 1].
rollout_fraction() {
  local f="${1:-}"
  if [[ -z "$f" ]]; then
    echo 1
    return 0
  fi
  if [[ ! "$f" =~ ^(0(\.[0-9]+)?|1(\.0+)?|\.[0-9]+)$ ]] ||
    ! awk -v f="$f" 'BEGIN { exit !(f > 0 && f <= 1) }'; then
    echo "PLAY_ROLLOUT_FRACTION no válido: '$f'. Tiene que ser un número mayor que 0 y como mucho 1." >&2
    return 1
  fi
  echo "$f"
}

# production_body <code> <fraction> <notes>: body for PUT .../tracks/production. With 1 the
# release is completed; with less, it is a staged rollout to that share of users.
production_body() {
  jq -cn --arg code "$1" --arg f "$2" --arg notes "$3" --arg lang "$NOTES_LANGUAGE" '
    ({versionCodes: [$code], releaseNotes: [{language: $lang, text: $notes}]}) as $base
    | (if ($f | tonumber) >= 1 then $base + {status: "completed"}
       else $base + {status: "inProgress", userFraction: ($f | tonumber)} end) as $release
    | {track: "production", releases: [$release]}'
}

# api_error <json>: prints the API error message, if the response is an error.
api_error() {
  jq -r 'if type == "object" and has("error") then (.error.message // (.error | tostring)) else empty end' <<<"$1" 2>/dev/null || true
}

# ─── Network ─────────────────────────────────────────────────────────────────────────────

die() {
  echo "::error::$*" >&2
  exit 1
}

b64url() {
  openssl base64 -A | tr '+/' '-_' | tr -d '='
}

get_token() {
  local json="${GOOGLE_PLAY_SERVICE_ACCOUNT_JSON:-}"
  [[ -n "$json" ]] || die "GOOGLE_PLAY_SERVICE_ACCOUNT_JSON no está configurado."
  local email key_file now header claims unsigned signature response token
  email=$(jq -r '.client_email // empty' <<<"$json")
  [[ -n "$email" ]] || die "La cuenta de servicio no tiene client_email."
  key_file=$(mktemp)
  # The trap expands now, on purpose: key_file is local and gone when the shell exits.
  # shellcheck disable=SC2064
  trap "rm -f '$key_file'" EXIT
  jq -r '.private_key // empty' <<<"$json" > "$key_file"
  [[ -s "$key_file" ]] || die "La cuenta de servicio no tiene private_key."

  now=$(date +%s)
  header=$(printf '%s' '{"alg":"RS256","typ":"JWT"}' | b64url)
  claims=$(jq -cn --arg iss "$email" --arg aud "$PLAY_TOKEN_URL" --argjson now "$now" \
    '{iss: $iss, scope: "https://www.googleapis.com/auth/androidpublisher", aud: $aud, iat: $now, exp: ($now + 3600)}' | b64url)
  unsigned="$header.$claims"
  signature=$(printf '%s' "$unsigned" | openssl dgst -sha256 -sign "$key_file" | b64url)
  rm -f "$key_file"

  response=$(curl -sS --fail-with-body -X POST "$PLAY_TOKEN_URL" \
    -d "grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer" \
    -d "assertion=$unsigned.$signature") || die "No se pudo obtener el token de Play: $response"
  token=$(jq -r '.access_token // empty' <<<"$response")
  [[ -n "$token" ]] || die "La respuesta del token no trae access_token."
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
    # stderr, so the mask command is not captured along with the token.
    echo "::add-mask::$token" >&2
  fi
  echo "$token"
}

# api <method> <path under the package> [body]: prints the response; fails on an API error.
api() {
  local method="$1" path="$2" body="${3:-}" response error
  local args=(-sS --fail-with-body -X "$method" -H "Authorization: Bearer $TOKEN")
  if [[ -n "$body" ]]; then
    args+=(-H "Content-Type: application/json" --data-binary "$body")
  fi
  if ! response=$(curl "${args[@]}" "$PLAY_API_URL/$PACKAGE_NAME/$path"); then
    die "Play respondió con error a $method $path: $response"
  fi
  error=$(api_error "$response")
  [[ -z "$error" ]] || die "Play respondió con error a $method $path: $error"
  printf '%s' "$response"
}

open_edit() {
  local id
  id=$(api POST edits | jq -r '.id // empty')
  [[ -n "$id" ]] || die "Play no devolvió el id de la edición."
  echo "$id"
}

# Best effort: an edit that is never committed expires on its own. The subshell keeps the
# exit of die inside api from ending the script.
discard_edit() {
  (api DELETE "edits/$1") > /dev/null 2>&1 || true
}

require_code() {
  [[ "${1:-}" =~ ^[0-9]+$ ]] || die "versionCode no válido: '${1:-}'."
}

cmd_bundle_exists() {
  require_code "${1:-}"
  local edit bundles
  edit=$(open_edit)
  bundles=$(api GET "edits/$edit/bundles")
  discard_edit "$edit"
  bundle_has_code "$bundles" "$1"
}

cmd_next_code() {
  require_code "${1:-}"
  local edit bundles
  edit=$(open_edit)
  bundles=$(api GET "edits/$edit/bundles")
  discard_edit "$edit"
  next_free_code "$bundles" "$1"
}

cmd_track_has() {
  [[ -n "${1:-}" ]] || die "Falta la pista."
  require_code "${2:-}"
  local edit track
  edit=$(open_edit)
  track=$(api GET "edits/$edit/tracks/$1")
  discard_edit "$edit"
  track_has_code "$track" "$2"
}

cmd_promote() {
  require_code "${1:-}"
  local code="$1" fraction notes_file notes edit beta
  fraction=$(rollout_fraction "${PLAY_ROLLOUT_FRACTION:-}") || die "PLAY_ROLLOUT_FRACTION no válido: '${PLAY_ROLLOUT_FRACTION:-}'."
  notes_file="${NOTES_FILE:-distribution/whatsnew/whatsnew-es-ES}"
  [[ -s "$notes_file" ]] || die "No hay Novedades en $notes_file."
  notes=$(cat "$notes_file")

  edit=$(open_edit)
  beta=$(api GET "edits/$edit/tracks/beta")
  if [[ "$(track_has_code "$beta" "$code")" != "true" ]]; then
    discard_edit "$edit"
    die "El versionCode $code no está en la pista beta: no se promociona nada."
  fi
  api PUT "edits/$edit/tracks/production" "$(production_body "$code" "$fraction" "$notes")" > /dev/null
  api POST "edits/$edit:commit" > /dev/null
  echo "versionCode $code promocionado a producción (fracción $fraction)."
}

main() {
  [[ -n "${PACKAGE_NAME:-}" ]] || die "PACKAGE_NAME no está configurado."
  local command="${1:-}"
  shift || true
  case "$command" in
    token) get_token ;;
    bundle-exists) TOKEN=$(get_token); cmd_bundle_exists "$@" ;;
    next-code) TOKEN=$(get_token); cmd_next_code "$@" ;;
    track-has) TOKEN=$(get_token); cmd_track_has "$@" ;;
    promote)
      # The fraction is checked before asking for a token, so a bad value never reaches Play.
      rollout_fraction "${PLAY_ROLLOUT_FRACTION:-}" > /dev/null || exit 1
      TOKEN=$(get_token)
      cmd_promote "$@"
      ;;
    *) die "Uso: play-release.sh token | bundle-exists <code> | next-code <code> | track-has <track> <code> | promote <code>" ;;
  esac
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  main "$@"
fi
