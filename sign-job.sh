#!/usr/bin/env bash
# Signing job (GitHub Actions, fresh machine, trusted code only). Takes the build job's unsigned APK
# and facts from $IN, gets the app's key from Life OS (or creates a new one), signs, uploads the APK
# and log, and reports the result. The key exists only in this job and is deleted at the end.
set -uo pipefail
: "${LIFEOS_URL:?}" "${BUILDER_SECRET:?}" "${BUILD_ID:?}" "${IN:?}"
AUTH="$BUILDER_SECRET"
JOB="$RUNNER_TEMP/sign"; mkdir -p "$JOB"; chmod 700 "$JOB"; trap 'rm -rf "$JOB"' EXIT
LOG="$JOB/build.log"
source "$(dirname "$0")/runner-lib.sh"
# The build job's log (already scrubbed of its token), limited in size.
if [[ -f "$IN/build.log" ]]; then head -c 50000000 "$IN/build.log" > "$LOG"; else echo "==> The build machine stopped before it sent its log." > "$LOG"; fi

# Facts from the build job. It ran the project's code, so its meta file is read as plain text:
# known keys only, simple values only, never executed.
declare -A M=()
if [[ -f "$IN/meta" ]]; then
  while IFS= read -r line || [[ -n "$line" ]]; do
    k="${line%%=*}"; v="${line#*=}"
    [[ "$line" == *=* && "$k" =~ ^(project_type|build_type|toolchain|attempts|extra_attempts|error)$ ]] || continue
    v="$(printf '%s' "$v" | tr -cd '[:print:]' | cut -c1-500)"; M[$k]="$v"
  done < <(head -c 100000 "$IN/meta")
fi
[[ "${M[attempts]:-}" =~ ^[0-9]{1,3}$ ]] || M[attempts]=1
[[ "${M[extra_attempts]:-}" =~ ^[0-9]{1,3}$ ]] || M[extra_attempts]=0

finish() {
  local status="$1" error="${2:-}"
  # Full scrubbed log to storage (best effort), then the status with a short tail.
  # A fresh link for each try, so a slow or dropped upload never leaves a successful build without its log.
  scrub < "$LOG" > "$LOG.clean"
  local log_url try
  for try in 1 2 3; do
    log_url="$(jq -n --arg id "$BUILD_ID" '{action:"log_url",build_id:$id}' | call 2>/dev/null | jq -r '.url // empty')"
    [[ -n "$log_url" ]] && curl -fsS --proto '=https' --connect-timeout 30 --max-time 120 --retry 2 --retry-all-errors -X PUT -H "Content-Type: text/plain; charset=utf-8" -T "$LOG.clean" "$log_url" >/dev/null && break
    echo "Log upload try $try failed" >&2; sleep $(( try * 5 ))
  done
  local tail_txt
  tail_txt="$(python3 -c 'import sys; b=open(sys.argv[1],"rb").read()[-12000:]; sys.stdout.write(b.decode("utf-8","ignore"))' "$LOG.clean")"
  local attempts_total=$(( 10#${M[attempts]} + 10#${M[extra_attempts]} ))
  if jq -n --arg id "$BUILD_ID" --arg st "$status" --arg err "$error" --arg log "$tail_txt" \
    --arg pt "${M[project_type]:-}" --arg cert "${cert_sha256:-}" --arg vn "${version_name:-}" --arg vc "${version_code:-}" --arg tc "${M[toolchain]:-}" --arg bt "${M[build_type]:-}" \
    --arg att "$attempts_total" --arg size "${APK_SIZE:-0}" --arg smk "${SMOKE:-}" \
    --arg min_sdk "${min_sdk:-}" --arg target_sdk "${target_sdk:-}" --arg abis "${abis:-}" --arg perms "${permissions:-}" \
    '{action:"finish",build_id:$id,status:$st,error:$err,log_tail:$log,project_type:$pt,cert_sha256:$cert,version_name:$vn,version_code:($vc|tonumber? // null),toolchain:$tc,build_type:$bt,smoke:$smk,attempts:($att|tonumber? // 1),apk_bytes:($size|tonumber),min_sdk:($min_sdk|tonumber? // null),target_sdk:($target_sdk|tonumber? // null),abis:($abis|split(",")|map(select(length>0))),permissions:($perms|split(",")|map(select(length>0)))}' | call >/dev/null; then
    touch "$RUNNER_TEMP/sign-reported"
    return 0
  fi
  return 1
}
fail() { echo "ERROR: $1" >> "$LOG"; finish failed "$1" || true; exit 1; }

# Straight to storage: one upload for normal APKs, equal parts (each retried on its own) for large ones.
upload_apk() {
  local resp err url
  if (( APK_SIZE <= 256 * 1048576 )); then
    resp="$(jq -n --arg id "$BUILD_ID" --argjson size "$APK_SIZE" '{action:"upload_url",build_id:$id,size:$size}' | ask)"
    url="$(jq -r '.url // empty' <<<"$resp" 2>/dev/null)"; err="$(jq -r '.error // empty' <<<"$resp" 2>/dev/null)"
    [[ -n "$url" ]] || fail "${err:-Could not get an upload link.}"
    curl -fsS --proto '=https' --connect-timeout 30 --max-time 600 --retry 5 --retry-all-errors -X PUT -H "Content-Type: application/vnd.android.package-archive" -T "$JOB/app.apk" "$url" >/dev/null || fail "Could not upload the APK."
    return 0
  fi
  resp="$(jq -n --arg id "$BUILD_ID" --argjson size "$APK_SIZE" '{action:"apk_multipart",build_id:$id,size:$size}' | ask)"
  err="$(jq -r '.error // empty' <<<"$resp" 2>/dev/null)"
  local ps; ps="$(jq -r '.part_size // empty' <<<"$resp" 2>/dev/null)"
  [[ "$ps" =~ ^[1-9][0-9]*$ ]] || fail "${err:-Could not get an upload link.}"
  echo "==> Uploading the APK in $(jq '.urls|length' <<<"$resp") parts" >> "$LOG"
  mkdir -p "$JOB/parts" && split -b "$ps" -d -a 5 "$JOB/app.apk" "$JOB/parts/p." || fail "Could not upload the APK."
  local i=0 f
  for f in "$JOB/parts"/p.*; do
    url="$(jq -r ".urls[$i] // empty" <<<"$resp")"
    [[ -n "$url" ]] || fail "Could not upload the APK."
    curl -fsS --proto '=https' --connect-timeout 30 --max-time 600 --retry 6 --retry-all-errors -X PUT -T "$f" "$url" >/dev/null || fail "Could not upload the APK."
    rm -f "$f"; i=$((i + 1))
  done
  jq -n --arg id "$BUILD_ID" '{action:"apk_complete",build_id:$id}' | call >/dev/null || fail "Could not upload the APK."
}

if [[ ! -s "$IN/app-unsigned.apk" ]]; then
  if [[ -n "${M[error]:-}" ]]; then fail "${M[error]}"; fi
  fail "The build runner stopped unexpectedly."
fi
cp "$IN/app-unsigned.apk" "$JOB/unsigned.apk"

# The app's key: the saved one, or a new one (saved to Life OS before it signs anything).
SIGN="$(jq -n --arg id "$BUILD_ID" '{action:"signing",build_id:$id}' | call)" || fail "Could not get the signing key."
sget() { jq -r ".signing$1 // empty" <<<"$SIGN"; }
for k in .store_password .key_password; do v="$(sget "$k")"; [[ -n "$v" ]] && { echo "::add-mask::$v"; SECRETS+=("$v"); }; done
export KS_FILE="$JOB/key.p12" KS_ALIAS="$(sget .key_alias)" KS_STORE_PASS="$(sget .store_password)" KS_KEY_PASS="$(sget .key_password)"
if [[ "$(sget .mode)" == "existing" ]]; then
  ks_b64="$(sget .keystore_b64)"
  [[ -n "$ks_b64" ]] || fail "Could not read the signing key."
  printf '%s' "$ks_b64" | base64 -d > "$KS_FILE" || fail "Could not read the signing key."
  [[ -s "$KS_FILE" ]] || fail "Could not read the signing key."
  unset ks_b64
else
  echo "==> Creating a new signing key for this app" >> "$LOG"
  keytool -genkeypair -keystore "$KS_FILE" -storetype PKCS12 -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass:env KS_STORE_PASS -keypass:env KS_KEY_PASS -dname "$(sget .dname)" >> "$LOG" 2>&1 || fail "Could not create a signing key."
  jq -n --arg id "$BUILD_ID" --arg ks "$(base64 -w0 "$KS_FILE")" '{action:"keystore",build_id:$id,keystore_b64:$ks}' | call >/dev/null || fail "Could not save the new signing key."
fi
unset SIGN

export OUT_META="$JOB/sign-meta"; : > "$OUT_META"
bash "$(dirname "$0")/sign.sh" "$JOB/unsigned.apk" "$JOB/app.apk" >> "$LOG" 2>&1 || { rm -f "$KS_FILE"; fail "Could not sign the APK. See the log below."; }
rm -f "$KS_FILE"; unset KS_STORE_PASS KS_KEY_PASS
mget() { sed -n "s/^$1=//p" "$OUT_META" | tail -1; }
cert_sha256="$(mget cert_sha256)" version_name="$(mget version_name)" version_code="$(mget version_code)"
min_sdk="$(mget min_sdk)" target_sdk="$(mget target_sdk)" abis="$(mget abis)" permissions="$(mget permissions)"
APK_SIZE="$(stat -c %s "$JOB/app.apk")"
upload_apk
# The launch test runs in the next job (emulator); hand the signed APK over.
if [[ -n "${SMOKE_DIR:-}" ]]; then 
  if [[ -n "${abis:-}" && "$abis" != "universal" && ! ",$abis," =~ ,(x86_64|x86), ]]; then
    echo "==> Skipping x86_64 launch test (APK is ARM-only: $abis)" >> "$LOG"
    SMOKE=skipped
  else
    mkdir -p "$SMOKE_DIR" && cp "$JOB/app.apk" "$SMOKE_DIR/app.apk" && SMOKE=pending
    if [[ -n "${GITHUB_OUTPUT:-}" ]]; then echo "smoke=yes" >> "$GITHUB_OUTPUT"; fi
  fi
fi  
finish done || exit 1
