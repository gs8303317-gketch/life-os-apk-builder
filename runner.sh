#!/usr/bin/env bash
# Build job (GitHub Actions). Runs the project's own build code, so it holds no keys and no builder
# secret: only the token Life OS made for this one build. Gets the job, downloads the project, builds
# an unsigned APK and leaves it with the scrubbed log and facts (meta) in $OUT for the signing job.
set -uo pipefail
: "${LIFEOS_URL:?}" "${RUNNER_TOKEN:?}" "${BUILD_ID:?}" "${OUT:?}"
mkdir -p "$OUT"; LOG="$OUT/build.raw.log"; AUTH="$RUNNER_TOKEN"
source "$(dirname "$0")/runner-lib.sh"
JOB="$RUNNER_TEMP/job"; mkdir -p "$JOB"; chmod 700 "$JOB"
export OUT_META="$OUT/meta"; : > "$OUT_META"
done_with() {   # $1 = ok | failed, $2 = error message
  [[ -n "${2:-}" ]] && { echo "ERROR: $2" >> "$LOG"; printf 'error=%s\n' "$(tr '\n\r' '  ' <<<"$2")" >> "$OUT_META"; }
  scrub < "$LOG" > "$OUT/build.log"; rm -f "$LOG"
  rm -rf "$JOB"; [[ "$1" == ok ]]; exit $?
}

START="$(jq -n --arg id "$BUILD_ID" '{action:"start",build_id:$id}' | call)" || done_with failed "Life OS did not hand out this build (it may have been cancelled or already started)."
get() { jq -r "$1 // empty" <<<"$START"; }
export LIFEOS_LABEL="$(get .details.label)" LIFEOS_PACKAGE="$(get .details.package)" LIFEOS_ICON="" APP_NAME="$(get .app_name)" LIFEOS_MIN_VERSION_CODE="$(get .min_version_code)"
if [[ -n "$(get .details.icon_url)" ]]; then curl -fsS --retry 3 -o "$JOB/icon.png" "$(get .details.icon_url)" && LIFEOS_ICON="$JOB/icon.png"; fi
jq -n --arg id "$BUILD_ID" '{action:"progress",build_id:$id}' | call >/dev/null || true
# Download straight from storage. Resumes where it stopped and asks for a fresh link when one expires.
SRC_BYTES="$(get .source_bytes)"; SRC_URL="$(get .source_url)"
echo "==> Downloading the project ($(( ${SRC_BYTES:-0} / 1048576 )) MB); $(df -BG --output=avail "$RUNNER_TEMP" | tail -1 | tr -d ' ') free on the build machine" >> "$LOG"
for try in 1 2 3 4 5 6; do
  [[ -n "$SRC_BYTES" && -f "$JOB/source.zip" && "$(stat -c %s "$JOB/source.zip")" == "$SRC_BYTES" ]] && break
  curl -fsS --retry 5 --retry-all-errors --connect-timeout 30 -C - -o "$JOB/source.zip" "$SRC_URL" && [[ -z "$SRC_BYTES" ]] && break
  sleep $(( try * 5 ))
  SRC_URL="$(jq -n --arg id "$BUILD_ID" '{action:"source_url",build_id:$id}' | call | jq -r '.url // empty')" || true
done
[[ -f "$JOB/source.zip" && ( -z "$SRC_BYTES" || "$(stat -c %s "$JOB/source.zip")" == "$SRC_BYTES" ) ]] || done_with failed "Could not download the project file."
unset START SRC_URL
export LIFEOS_DELETE_ZIP=1

# The project's build code must not see the token either.
if env -u RUNNER_TOKEN -u AUTH bash "$(dirname "$0")/build.sh" "$JOB/source.zip" "$OUT/app-unsigned.apk" 2>&1 | tee -a "$LOG"; [[ ${PIPESTATUS[0]} -eq 0 ]]; then
  done_with ok
fi
rm -f "$OUT/app-unsigned.apk"
too_big="$(grep -m1 -o 'TOO BIG: .*' "$LOG" | cut -c10-)"
done_with failed "${too_big:-The build failed. See the log below.}"
