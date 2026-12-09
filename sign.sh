#!/usr/bin/env bash
# Signs an APK made by build.sh with the app's key: zipalign, apksigner (replaces any signature the
# project put on it), verify. Runs in the trusted signing job, never where project code runs.
# Usage: sign.sh <unsigned.apk> <out.apk>
# Env: KS_FILE KS_STORE_PASS KS_ALIAS KS_KEY_PASS, ANDROID_SDK_ROOT; OUT_META (optional, key=value lines)
set -euo pipefail
IN="$1"; OUT="$2"
: "${KS_FILE:?}" "${KS_STORE_PASS:?}" "${KS_ALIAS:?}" "${KS_KEY_PASS:?}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"; [[ -d "$SDK" ]] || { echo "Android SDK not found" >&2; exit 1; }
meta() { [[ -n "${OUT_META:-}" ]] && printf '%s=%s\n' "$1" "$(tr '\n\r' '  ' <<<"$2" | sed 's/ *$//')" >> "$OUT_META" || true; }
log() { echo "==> $*"; }
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
log "Signing with $(basename "$BT") build tools"
"$BT/zipalign" -f -p 4 "$IN" "$T/aligned.apk"
"$BT/apksigner" sign --ks "$KS_FILE" --ks-key-alias "$KS_ALIAS" --ks-pass env:KS_STORE_PASS --key-pass env:KS_KEY_PASS --out "$OUT" "$T/aligned.apk"
"$BT/apksigner" verify "$OUT"
CERT="$("$BT/apksigner" verify --print-certs "$OUT" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)"
meta cert_sha256 "$CERT"
BADGE="$("$BT/aapt2" dump badging "$OUT" 2>/dev/null || true)"
meta version_name "$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$BADGE" | head -1)"
meta version_code "$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" <<<"$BADGE" | head -1)"
meta min_sdk "$(sed -n "s/^sdkVersion:'\([0-9]*\)'.*/\1/p" <<<"$BADGE" | head -1)"
meta target_sdk "$(sed -n "s/^targetSdkVersion:'\([0-9]*\)'.*/\1/p" <<<"$BADGE" | head -1)"
ABIS="$(sed -n "s/^native-code: //p" <<<"$BADGE" | tr -d "'" | tr ' ' '\n' | grep -E '^[a-zA-Z0-9_-]+$' | sort -u | paste -sd, - || true)"
meta abis "${ABIS:-universal}"
PERMS="$(sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" <<<"$BADGE" | sed 's/^android\.permission\.//' | sort -u | head -25 | paste -sd, - || true)"
meta permissions "$PERMS"
log "Signed APK ready ($(du -h "$OUT" | cut -f1)), certificate SHA-256 $CERT"
