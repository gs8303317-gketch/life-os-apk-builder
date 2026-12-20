#!/usr/bin/env bash
# Builds one self-test project with a builder engine and writes result.json + build.log.
# Usage: selftest/run.sh <fixture> <engine dir> <output dir>
# Signs with the test key in this folder (never a real app key).
set -uo pipefail
NAME="$1"; ENGINE="$(cd "$2" && pwd)"; OUT="$(mkdir -p "$3" && cd "$3" && pwd)"
[[ "$NAME" =~ ^[a-z0-9]+$ ]] || { echo "Invalid fixture name: $NAME" >&2; exit 2; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"; FIX="$HERE/fixtures"
GITHUB_FIXTURE="${GITHUB_FIXTURE:-android/architecture-samples@ee66e1526b84c026615df032c705842b7d2a521f}"
WORK="$(mktemp -d)"; SRC="$WORK/source.zip"; LOG="$OUT/build.log"; META="$WORK/meta"; : > "$META"

case "$NAME" in
  aegis) cp "$FIX/aegis.zip" "$SRC";;
  memory) # The kotlin project with far too little Gradle heap: checks the memory retry.
     cp -r "$FIX/kotlin" "$WORK/memory" && sed -i 's/-Xmx2g/-Xmx64m -XX:MaxMetaspaceSize=96m/' "$WORK/memory/gradle.properties"
     FIXDIR="$WORK/memory";;
  github) curl -fsSL --proto '=https' --connect-timeout 30 --max-time 300 --retry 3 -o "$SRC" "https://codeload.github.com/${GITHUB_FIXTURE%@*}/zip/${GITHUB_FIXTURE#*@}";;
  *) [[ -d "$FIX/$NAME" ]] || { echo "Unknown fixture $NAME" >&2; exit 2; }; FIXDIR="$FIX/$NAME";;
esac
if [[ -n "${FIXDIR:-}" ]]; then
     # Same layout as an upload: one top folder, hidden files included.
     python3 - "$FIXDIR" "$SRC" "$NAME" <<'PY'
import os, sys, zipfile
src, out, top = sys.argv[1:4]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for root, _, files in os.walk(src):
        for f in files:
            p = os.path.join(root, f)
            info = zipfile.ZipInfo.from_file(p, os.path.join(top, os.path.relpath(p, src)))
            z.writestr(info, open(p, "rb").read(), zipfile.ZIP_DEFLATED)
PY
fi

# Inputs Life OS sends with every build.
export APP_NAME="Selftest $NAME" LIFEOS_MIN_VERSION_CODE=5 LIFEOS_LABEL="" LIFEOS_PACKAGE="" LIFEOS_ICON="" OUT_META="$META"
if [[ "$NAME" == kotlin ]]; then
  # App details path: name, package id and icon chosen in Life OS.
  export LIFEOS_LABEL="Selftest Label" LIFEOS_PACKAGE="com.lifeos.selftest.renamed" LIFEOS_ICON="$FIX/icon.png"
fi
KS=(KS_FILE="$HERE/test-key.p12" KS_ALIAS=selftest KS_STORE_PASS=selftest-only KS_KEY_PASS=selftest-only)

start=$(date +%s); rc=0
if [[ -f "$ENGINE/sign.sh" ]]; then
  # Current engine: unsigned build (no keys in its environment), then signing.
  bash "$ENGINE/build.sh" "$SRC" "$WORK/unsigned.apk" > "$LOG" 2>&1 || rc=$?
  (( rc == 0 )) && { env "${KS[@]}" bash "$ENGINE/sign.sh" "$WORK/unsigned.apk" "$OUT/app.apk" >> "$LOG" 2>&1 || rc=$?; }
else
  # Older engine: build.sh builds and signs.
  env "${KS[@]}" bash "$ENGINE/build.sh" "$SRC" "$OUT/app.apk" > "$LOG" 2>&1 || rc=$?
fi
secs=$(( $(date +%s) - start ))

get() { sed -n "s/^$1=//p" "$META" | tail -1 | sed "s/^'\(.*\)'$/\1/; s/^\\$'\(.*\)'$/\1/"; }
cert="" vc="" vn="" pkg="" label="" bytes=0
if (( rc == 0 )) && [[ -f "$OUT/app.apk" ]]; then
  BT="$(ls -d "${ANDROID_HOME:-$ANDROID_SDK_ROOT}"/build-tools/* | sort -V | tail -1)"
  cert="$("$BT/apksigner" verify --print-certs "$OUT/app.apk" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)"
  badge="$("$BT/aapt2" dump badging "$OUT/app.apk" 2>/dev/null)"
  vc="$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" <<<"$badge" | head -1)"
  vn="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$badge" | head -1)"
  pkg="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$badge" | head -1)"
  label="$(sed -n "s/^application-label:'\(.*\)'$/\1/p" <<<"$badge" | head -1)"
  bytes="$(stat -c %s "$OUT/app.apk")"
fi
jq -n --arg f "$NAME" --argjson ok "$([[ $rc == 0 && -n "$cert" ]] && echo true || echo false)" --argjson s "$secs" \
  --arg type "$(get project_type)" --arg bt "$(get build_type)" --arg cert "$cert" --arg vc "$vc" --arg vn "$vn" \
  --arg pkg "$pkg" --arg label "$label" --arg att "$(get attempts)" --arg extra "$(get extra_attempts)" --argjson bytes "$bytes" \
  --arg tail "$(grep -E '==> (STOP|FALLBACK|Fix|ERROR)|^ERROR' "$LOG" | tail -5)" \
  '{fixture:$f,ok:$ok,seconds:$s,project_type:$type,build_type:$bt,cert:$cert,version_code:$vc,version_name:$vn,package:$pkg,label:$label,attempts:$att,extra_attempts:$extra,apk_bytes:$bytes,notes:$tail}' > "$OUT/result.json"
cat "$OUT/result.json"
rm -rf "$WORK"
[[ $rc == 0 ]]
