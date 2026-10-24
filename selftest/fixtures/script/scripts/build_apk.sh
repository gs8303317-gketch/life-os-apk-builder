#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
CONFIG_FILE="$PROJECT_DIR/app/version.properties"
[[ -f "$CONFIG_FILE" ]] || { echo "Missing $CONFIG_FILE" >&2; exit 1; }
# shellcheck disable=SC1090
set -a; source "$CONFIG_FILE"; set +a

for name in VERSION_NAME VERSION_CODE MIN_SDK TARGET_SDK COMPILE_SDK BUILD_TOOLS APPLICATION_ID APK_BASENAME; do
  [[ -n "${!name:-}" ]] || { echo "Missing $name in version.properties" >&2; exit 1; }
done

: "${SIGNING_KEYSTORE:?Set SIGNING_KEYSTORE to the private keystore path}"
: "${SIGNING_STORE_PASSWORD:?Set SIGNING_STORE_PASSWORD}"
: "${SIGNING_KEY_ALIAS:?Set SIGNING_KEY_ALIAS}"
: "${SIGNING_KEY_PASSWORD:?Set SIGNING_KEY_PASSWORD}"
[[ -f "$SIGNING_KEYSTORE" ]] || { echo "Signing keystore not found." >&2; exit 1; }

BUILD_DIR="$PROJECT_DIR/build/apk"
DIST_DIR="$PROJECT_DIR/dist"
SDK_DIR="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
JDK_DIR="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}" 

[[ -n "$SDK_DIR" ]] || { echo "Set ANDROID_SDK_ROOT to your Android SDK directory." >&2; exit 1; }
ANDROID_JAR="$SDK_DIR/platforms/android-$COMPILE_SDK/android.jar"
TOOLS_DIR="$SDK_DIR/build-tools/$BUILD_TOOLS"
AAPT2="$TOOLS_DIR/aapt2"
D8="$TOOLS_DIR/d8"
ZIPALIGN="$TOOLS_DIR/zipalign"
APKSIGNER="$TOOLS_DIR/apksigner"

for required in "$ANDROID_JAR" "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER"; do
  [[ -f "$required" ]] || { echo "Missing Android SDK tool: $required" >&2; exit 1; }
done

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/compiled" "$BUILD_DIR/generated" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$DIST_DIR"
rm -f "$DIST_DIR/${APK_BASENAME}_v"*.apk "$DIST_DIR/${APK_BASENAME}_v"*.apk.idsig

"$AAPT2" compile --dir "$PROJECT_DIR/app/src/main/res" -o "$BUILD_DIR/compiled/resources.zip"
LINK_ARGS=(
  -o "$BUILD_DIR/resources-unsigned.apk"
  -I "$ANDROID_JAR"
  --manifest "$PROJECT_DIR/app/src/main/AndroidManifest.xml"
  --java "$BUILD_DIR/generated"
  --min-sdk-version "$MIN_SDK"
  --target-sdk-version "$TARGET_SDK"
  --version-code "$VERSION_CODE"
  --version-name "$VERSION_NAME"
  -R "$BUILD_DIR/compiled/resources.zip"
  --auto-add-overlay
)
if [[ -d "$PROJECT_DIR/app/src/main/assets" ]]; then
  LINK_ARGS+=( -A "$PROJECT_DIR/app/src/main/assets" )
fi
"$AAPT2" link "${LINK_ARGS[@]}"

find "$PROJECT_DIR/app/src/main/java" "$BUILD_DIR/generated" -name '*.java' -type f | sort > "$BUILD_DIR/sources.list"
javac --release 8 -Xlint:all,-options -classpath "$ANDROID_JAR" -d "$BUILD_DIR/classes" @"$BUILD_DIR/sources.list"
jar cf "$BUILD_DIR/classes.jar" -C "$BUILD_DIR/classes" .
"$D8" --lib "$ANDROID_JAR" --lib "$JDK_DIR" --min-api "$MIN_SDK" --output "$BUILD_DIR/dex" "$BUILD_DIR/classes.jar"

cp "$BUILD_DIR/resources-unsigned.apk" "$BUILD_DIR/with-dex-unaligned.apk"
(
  cd "$BUILD_DIR/dex"
  zip -q -j "$BUILD_DIR/with-dex-unaligned.apk" classes.dex
)
"$ZIPALIGN" -f 4 "$BUILD_DIR/with-dex-unaligned.apk" "$BUILD_DIR/aligned.apk"

OUTPUT_APK="$DIST_DIR/${APK_BASENAME}_v${VERSION_NAME}.apk"
SIGNED_APK="$BUILD_DIR/signed.apk"
"$APKSIGNER" sign \
  --ks "$SIGNING_KEYSTORE" \
  --ks-key-alias "$SIGNING_KEY_ALIAS" \
  --ks-pass "pass:$SIGNING_STORE_PASSWORD" \
  --key-pass "pass:$SIGNING_KEY_PASSWORD" \
  --out "$SIGNED_APK" \
  "$BUILD_DIR/aligned.apk"

"$APKSIGNER" verify --verbose --print-certs "$SIGNED_APK"
cp "$SIGNED_APK" "$OUTPUT_APK"
if [[ -f "$SIGNED_APK.idsig" ]]; then
  cp "$SIGNED_APK.idsig" "$OUTPUT_APK.idsig"
fi
"$APKSIGNER" verify --verbose "$OUTPUT_APK"
printf 'Built %s\n' "$OUTPUT_APK"
