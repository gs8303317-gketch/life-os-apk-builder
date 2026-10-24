#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
CONFIG_FILE="$PROJECT_DIR/app/version.properties"
# shellcheck disable=SC1090
set -a; source "$CONFIG_FILE"; set +a
APK="$PROJECT_DIR/dist/${APK_BASENAME}_v${VERSION_NAME}.apk"
SDK_DIR="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"

[[ -n "$SDK_DIR" && -f "$APK" ]] || { echo "Build the APK and set ANDROID_SDK_ROOT first." >&2; exit 1; }
TOOLS_DIR="$SDK_DIR/build-tools/$BUILD_TOOLS"
AAPT2="$TOOLS_DIR/aapt2"
APKSIGNER="$TOOLS_DIR/apksigner"
ZIPALIGN="$TOOLS_DIR/zipalign"
DEXDUMP="$TOOLS_DIR/dexdump"
BADGING="$PROJECT_DIR/build/apk-badging.txt"
MANIFEST_TREE="$PROJECT_DIR/build/apk-manifest.txt"
DEX_CLASSES="$PROJECT_DIR/build/apk-classes.txt"

for tool in "$AAPT2" "$APKSIGNER" "$ZIPALIGN" "$DEXDUMP"; do
  [[ -f "$tool" ]] || { echo "Missing Android SDK tool: $tool" >&2; exit 1; }
done

"$APKSIGNER" verify --verbose --print-certs "$APK"
"$ZIPALIGN" -c -v 4 "$APK" >/dev/null
unzip -t "$APK" >/dev/null
"$AAPT2" dump badging "$APK" > "$BADGING"
"$AAPT2" dump xmltree "$APK" --file AndroidManifest.xml > "$MANIFEST_TREE"
"$DEXDUMP" -f "$APK" > "$DEX_CLASSES"
grep -Fq "package: name='$APPLICATION_ID'" "$BADGING"
grep -Fq "minSdkVersion:'$MIN_SDK'" "$BADGING"
grep -Fq "targetSdkVersion:'$TARGET_SDK'" "$BADGING"
grep -Fq "versionCode='$VERSION_CODE' versionName='$VERSION_NAME'" "$BADGING"
grep -q 'android:name.*=".MainActivity"' "$MANIFEST_TREE"
grep -q 'android:exported.*=true' "$MANIFEST_TREE"
grep -q 'Class descriptor.*Lcom/govind/smartcalc/MainActivity;' "$DEX_CLASSES"
grep -q 'Class descriptor.*Lcom/govind/smartcalc/StartupGuard;' "$DEX_CLASSES"
if grep -q "uses-permission" "$BADGING"; then
  echo "Unexpected permission found in APK." >&2
  exit 1
fi
sha256sum "$APK"
printf 'PASS: signed %s v%s (%s), Android %s+, no declared permissions\n' "$APPLICATION_ID" "$VERSION_NAME" "$VERSION_CODE" "$MIN_SDK"
