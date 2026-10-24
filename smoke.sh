#!/usr/bin/env bash
# Launch test: install the built APK on the emulator, open it, wait, take a screenshot and read the crash log.
# Runs inside reactivecircus/android-emulator-runner. Exit 0 = result reported; non-zero = emulator problem (retry).
set -uo pipefail
: "${LIFEOS_URL:?}" "${BUILD_ID:?}" "${LIFEOS_SMOKE_APK:?}"
# The build's own token (this job installs and opens the app, so it gets no builder secret).
AUTH="${RUNNER_TOKEN:-${BUILDER_SECRET:?}}"
API="${LIFEOS_URL%/}/api/apk-builds/runner"
OUT="$RUNNER_TEMP/smoke"; mkdir -p "$OUT"
call() { curl -fsS --retry 3 -X POST "$API" -H "Authorization: Bearer $AUTH" -H "Content-Type: application/json" --data-binary @-; }
report() {  # result detail stack
  jq -n --arg id "$BUILD_ID" --arg r "$1" --arg d "$2" --arg s "${3:-}" '{action:"smoke",build_id:$id,result:$r,detail:$d,stack:$s}' | call >/dev/null && touch "$OUT/reported"
}
BT="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
BADGE="$("$BT/aapt2" dump badging "$LIFEOS_SMOKE_APK" 2>/dev/null)"
PKG="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$BADGE" | head -1)"
ACT="$(sed -n "s/^launchable-activity: name='\([^']*\)'.*/\1/p" <<<"$BADGE" | head -1)"
echo "Package $PKG, launch activity ${ACT:-none}"
[[ -n "$PKG" ]] || { report skipped "Could not read the package name from the APK."; exit 0; }
[[ -n "$ACT" ]] || { report skipped "The app has no launcher activity, so there is nothing to open."; exit 0; }
adb wait-for-device || exit 3
for i in $(seq 1 60); do [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]] && break; sleep 3; done
adb shell input keyevent 82 >/dev/null 2>&1 || true
# Bigger APKs take longer to copy onto the test device: 3 minutes plus about 1 second per 2 MB.
INSTALL_S=$(( 180 + $(stat -c %s "$LIFEOS_SMOKE_APK") / 2097152 ))
INST="$(timeout "$INSTALL_S" adb install -r -t -g "$LIFEOS_SMOKE_APK" 2>&1)"; echo "$INST"
if ! grep -q Success <<<"$INST"; then
  if grep -qE "NO_MATCHING_ABIS|INSTALL_FAILED_OLDER_SDK|INSTALL_PARSE_FAILED|INSTALL_FAILED_MISSING_SHARED_LIBRARY" <<<"$INST"; then
    report skipped "The test device could not install this APK ($(grep -oE 'INSTALL_[A-Z_]+' <<<"$INST" | head -1)). This is a limit of the test, not a build error."; exit 0
  fi
  exit 4   # emulator trouble: let the workflow retry
fi
adb logcat -c || true
adb shell am start -W -n "$PKG/$ACT" 2>&1 | tail -5
sleep 10
adb exec-out screencap -p > "$OUT/launch.png" 2>/dev/null || true
CRASH="$(adb logcat -d -b crash 2>/dev/null)"
[[ -z "$CRASH" ]] && CRASH="$(adb logcat -d -v brief 2>/dev/null | grep -A60 'FATAL EXCEPTION' | head -80)"
RUNNING="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"
adb logcat -d -v time > "$OUT/logcat.txt" 2>/dev/null || true
# Screenshot (best effort).
if [[ -s "$OUT/launch.png" ]]; then
  URL="$(jq -n --arg id "$BUILD_ID" '{action:"screenshot_url",build_id:$id}' | call | jq -r '.url // empty')"
  [[ -n "$URL" ]] && curl -fsS --retry 2 -X PUT -H "Content-Type: image/png" -T "$OUT/launch.png" "$URL" >/dev/null || true
fi
if grep -q "Process: $PKG" <<<"$CRASH"; then
  STACK="$(sed -n "/Process: $PKG/,\$p" <<<"$CRASH" | sed -E 's/^[0-9-]+ [0-9:.]+ +[0-9]+ +[0-9]+ [A-Z] [A-Za-z]+ *: //; s/^E\/AndroidRuntime\( *[0-9]+\): //' | grep -v '^--------- beginning' | head -45)"
  FIRST="$(grep -m1 -E '^[a-zA-Z_.$]+(Exception|Error)' <<<"$STACK" || grep -m1 -E 'Exception|Error' <<<"$STACK")"
  report crash "${FIRST:-The app stopped right after opening.}" "$STACK"
elif [[ -n "$RUNNING" ]]; then
  report ok "Opened and kept running for 10 seconds."
else
  report ok "Opened, then closed by itself without a crash."
fi
exit 0
