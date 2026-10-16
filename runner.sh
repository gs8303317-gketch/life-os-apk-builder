#!/usr/bin/env bash
# GitHub Actions entry point: fetch the job from Life OS, build, upload the APK, report status.
set -uo pipefail
: "${LIFEOS_URL:?}" "${BUILDER_SECRET:?}" "${BUILD_ID:?}"
[[ "$BUILD_ID" =~ ^[0-9a-f-]{36}$ ]] || { echo "Invalid build id"; exit 1; }
API="${LIFEOS_URL%/}/api/apk-builds/runner"
JOB="$RUNNER_TEMP/job"; mkdir -p "$JOB"; chmod 700 "$JOB"
LOG="$JOB/build.log"; SECRETS=()
call() { curl -fsS --retry 3 -X POST "$API" -H "Authorization: Bearer $BUILDER_SECRET" -H "Content-Type: application/json" --data-binary @-; }
scrub() { local t; t="$(cat)"; for s in "${SECRETS[@]}" "$BUILDER_SECRET"; do [[ -n "$s" ]] && t="${t//"$s"/***}"; done; printf '%s' "$t" | sed -E 's#(X-Amz-[A-Za-z]+=)[^& ]+#\1***#g'; }
finish() {
  local status="$1" error="${2:-}"
  # Full scrubbed log to R2 (best effort), then status with a short tail.
  local log_url; log_url="$(jq -n --arg id "$BUILD_ID" '{action:"log_url",build_id:$id}' | call 2>/dev/null | jq -r '.url // empty')"
  if [[ -n "$log_url" && -f "$LOG" ]]; then scrub < "$LOG" > "$LOG.clean"; curl -fsS --retry 2 -X PUT -H "Content-Type: text/plain; charset=utf-8" -T "$LOG.clean" "$log_url" >/dev/null || true; fi
  local tail_txt; tail_txt="$(tail -c 12000 "$LOG" 2>/dev/null | scrub)"
  jq -n --arg id "$BUILD_ID" --arg st "$status" --arg err "$error" --arg log "$tail_txt" \
    --arg pt "${project_type:-}" --arg cert "${cert_sha256:-}" --arg vn "${version_name:-}" --arg vc "${version_code:-}" --arg tc "${toolchain:-}" --arg att "$(( ${attempts:-1} + ${extra_attempts:-0} ))" --arg size "${APK_SIZE:-0}" --arg smk "${SMOKE:-}" \
    '{action:"finish",build_id:$id,status:$st,error:$err,log_tail:$log,project_type:$pt,cert_sha256:$cert,version_name:$vn,version_code:($vc|tonumber? // null),toolchain:$tc,smoke:$smk,attempts:($att|tonumber? // 1),apk_bytes:($size|tonumber)}' | call >/dev/null || true
}
fail() { echo "ERROR: $1" >> "$LOG"; finish failed "$1"; exit 1; }

START="$(jq -n --arg id "$BUILD_ID" '{action:"start",build_id:$id}' | call)" || { echo "Life OS refused the job"; exit 1; }
get() { jq -r "$1 // empty" <<<"$START"; }
for k in .signing.store_password .signing.key_password; do v="$(get "$k")"; [[ -n "$v" ]] && { echo "::add-mask::$v"; SECRETS+=("$v"); }; done
export LIFEOS_LABEL="$(get .details.label)" LIFEOS_PACKAGE="$(get .details.package)" LIFEOS_ICON=""
if [[ -n "$(get .details.icon_url)" ]]; then curl -fsS --retry 3 -o "$JOB/icon.png" "$(get .details.icon_url)" && LIFEOS_ICON="$JOB/icon.png"; fi
export KS_FILE="$JOB/key.p12" KS_ALIAS="$(get .signing.key_alias)" KS_STORE_PASS="$(get .signing.store_password)" KS_KEY_PASS="$(get .signing.key_password)" APP_NAME="$(get .app_name)" LIFEOS_MIN_VERSION_CODE="$(get .min_version_code)"
if [[ "$(get .signing.mode)" == "existing" ]]; then
  get .signing.keystore_b64 | base64 -d > "$KS_FILE" || fail "Could not read the signing key."
else
  echo "==> Creating a new signing key for this app" >> "$LOG"
  keytool -genkeypair -keystore "$KS_FILE" -storetype PKCS12 -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass:env KS_STORE_PASS -keypass:env KS_KEY_PASS -dname "$(get .signing.dname)" >> "$LOG" 2>&1 || fail "Could not create a signing key."
  jq -n --arg id "$BUILD_ID" --arg ks "$(base64 -w0 "$KS_FILE")" '{action:"keystore",build_id:$id,keystore_b64:$ks}' | call >/dev/null || fail "Could not save the new signing key."
fi
jq -n --arg id "$BUILD_ID" '{action:"progress",build_id:$id}' | call >/dev/null || true
curl -fsS --retry 3 -o "$JOB/source.zip" "$(get .source_url)" || fail "Could not download the project zip."
unset START

export OUT_META="$JOB/meta"
if bash "$(dirname "$0")/build.sh" "$JOB/source.zip" "$JOB/app.apk" 2>&1 | tee -a "$LOG"; [[ ${PIPESTATUS[0]} -eq 0 ]]; then
  set -a; source "$OUT_META"; set +a
  APK_SIZE="$(stat -c %s "$JOB/app.apk")"
  # Need a fresh upload URL (builds can outlast the first one).
  PUT_URL="$(jq -n --arg id "$BUILD_ID" '{action:"upload_url",build_id:$id}' | call | jq -r .url)" || fail "Could not get an upload link."
  curl -fsS --retry 3 -X PUT -H "Content-Type: application/vnd.android.package-archive" -T "$JOB/app.apk" "$PUT_URL" >/dev/null || fail "Could not upload the APK."
  # Launch test runs in the next workflow steps (emulator); hand the APK over.
  if [[ -n "${GITHUB_ENV:-}" ]]; then mkdir -p "$RUNNER_TEMP/smoke" && cp "$JOB/app.apk" "$RUNNER_TEMP/smoke/app.apk" && echo "LIFEOS_SMOKE_APK=$RUNNER_TEMP/smoke/app.apk" >> "$GITHUB_ENV" && SMOKE=pending; fi
  finish done
else
  [[ -f "$OUT_META" ]] && { set -a; source "$OUT_META"; set +a; }
  fail "The build failed. See the log below."
fi
rm -rf "$JOB"
