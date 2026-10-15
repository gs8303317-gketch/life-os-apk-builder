#!/usr/bin/env bash
# Detects an Android project type in a source zip, builds a release APK and signs it.
# Usage: build.sh <source.zip> <out.apk>
# Env: KS_FILE KS_STORE_PASS KS_ALIAS KS_KEY_PASS, APP_NAME (optional), ANDROID_SDK_ROOT, JAVA_HOME
# Writes the detected type to $OUT_META (key=value lines) when set.
set -euo pipefail
SRC_ZIP="$1"; OUT_APK="$2"
: "${KS_FILE:?}" "${KS_STORE_PASS:?}" "${KS_ALIAS:?}" "${KS_KEY_PASS:?}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"; [[ -d "$SDK" ]] || { echo "Android SDK not found" >&2; exit 1; }
export ANDROID_SDK_ROOT="$SDK" ANDROID_HOME="$SDK"
WORK="$(mktemp -d)"; SRC="$WORK/src"; mkdir -p "$SRC"
meta() { [[ -n "${OUT_META:-}" ]] && echo "$1=$2" >> "$OUT_META" || true; }
log() { echo "==> $*"; }

log "Unpacking source"
python3 - "$SRC_ZIP" "$SRC" <<'PY'
import sys, zipfile, os, stat
z = zipfile.ZipFile(sys.argv[1]); dest = os.path.realpath(sys.argv[2]); total = 0
for i in z.infolist():
    p = os.path.realpath(os.path.join(dest, i.filename))
    if not p.startswith(dest + os.sep) and p != dest: raise SystemExit(f"Unsafe path in zip: {i.filename}")
    if stat.S_ISLNK(i.external_attr >> 16): continue
    total += i.file_size
    if total > 2 * 1024**3: raise SystemExit("Unzipped project is larger than 2 GB")
    z.extract(i, dest)
    mode = (i.external_attr >> 16) & 0o777
    if mode and not i.is_dir(): os.chmod(p, mode | 0o600)
PY
rm -rf "$SRC/__MACOSX"
# Descend through single wrapper folders.
while true; do
  mapfile -t entries < <(find "$SRC" -mindepth 1 -maxdepth 1 ! -name '.DS_Store')
  [[ ${#entries[@]} -eq 1 && -d "${entries[0]}" ]] || break
  SRC="${entries[0]}"
done
cd "$SRC"

has_dep() { [[ -f package.json ]] && node -e 'const p=require("./package.json");const d={...p.dependencies,...p.devDependencies};process.exit(process.argv.slice(1).some(n=>n in d)?0:1)' "$@"; }
has_script() { [[ -f package.json ]] && node -e 'const p=require("./package.json");process.exit(p.scripts&&p.scripts[process.argv[1]]?0:1)' "$1"; }
find_gradle_root() {
  for d in . android app/android; do
    [[ -f "$d/gradlew" || -f "$d/settings.gradle" || -f "$d/settings.gradle.kts" || -f "$d/build.gradle" || -f "$d/build.gradle.kts" ]] && { echo "$d"; return; }
  done
  return 1
}
find_script() { for s in scripts/build_apk.sh build_apk.sh scripts/build-apk.sh build-apk.sh; do [[ -f "$s" ]] && { echo "$s"; return; }; done; return 1; }
find_web_root() {
  for d in dist build www out public .; do [[ -f "$d/index.html" ]] && { echo "$d"; return; }; done
  local f; f="$(find . -name index.html -not -path '*/node_modules/*' | awk '{print length, $0}' | sort -n | head -1 | cut -d' ' -f2-)"
  [[ -n "$f" ]] && { dirname "$f"; return; }
  f="$(find . -maxdepth 3 -name '*.html' -not -path '*/node_modules/*' | head -1)"
  [[ -n "$f" ]] && { cp "$f" "$(dirname "$f")/index.html"; dirname "$f"; return; }
  return 1
}
npm_install() { if [[ -f package-lock.json ]]; then npm ci --no-audit --no-fund; elif [[ -f yarn.lock ]]; then npx --yes yarn install --frozen-lockfile; elif [[ -f pnpm-lock.yaml ]]; then npx --yes pnpm install --frozen-lockfile; else npm install --no-audit --no-fund; fi; }

TYPE=""
if [[ -f pubspec.yaml ]]; then TYPE=flutter
elif has_dep @capacitor/android || ls capacitor.config.* >/dev/null 2>&1; then TYPE=capacitor
elif [[ -f config.xml ]] && grep -q 'cordova' config.xml package.json 2>/dev/null; then TYPE=cordova
elif has_dep react-native expo; then TYPE=react-native
elif find_gradle_root >/dev/null; then TYPE=gradle
elif find_script >/dev/null; then TYPE=script
elif [[ -f package.json ]] && has_script build && ! [[ -f dist/index.html || -f build/index.html ]]; then TYPE=web-build
elif find_web_root >/dev/null; then TYPE=web
else echo "Could not detect the project type. Supported: Gradle (Kotlin/Java), build_apk.sh script, Flutter, React Native/Expo, Capacitor, Cordova/Ionic, HTML/CSS/JS, React/Vite." >&2; exit 2; fi
log "Detected project type: $TYPE"; meta project_type "$TYPE"

# We sign every APK ourselves, so drop project release signing configs (they usually need missing keys).
INIT_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/init.d"; mkdir -p "$INIT_DIR"
cat > "$INIT_DIR/lifeos-unsigned-release.gradle" <<'GR'
allprojects {
  pluginManager.withPlugin("com.android.application") {
    extensions.getByName("androidComponents").finalizeDsl { ext ->
      def rel = ext.buildTypes.findByName("release")
      if (rel != null) rel.signingConfig = null
    }
  }
}
GR
trap 'rm -f "$INIT_DIR/lifeos-unsigned-release.gradle"' EXIT

gradle_cmd() {
  local root="$1"; shift
  if [[ -f "$root/gradlew" ]]; then chmod +x "$root/gradlew"; (cd "$root" && ./gradlew --no-daemon "$@")
  elif command -v gradle >/dev/null && [[ ! -f "$root/gradle/wrapper/gradle-wrapper.properties" ]]; then (cd "$root" && gradle --no-daemon "$@")
  else
    # No wrapper script: use the version from gradle-wrapper.properties when present.
    local url="https://services.gradle.org/distributions/gradle-8.10.2-bin.zip" props="$root/gradle/wrapper/gradle-wrapper.properties"
    if [[ -f "$props" ]]; then local u; u="$(sed -n 's/^distributionUrl=//p' "$props" | sed 's#\\:#:#g' | tr -d '\r')"; [[ "$u" =~ ^https://services\.gradle\.org/distributions/gradle-[0-9.]+-(bin|all)\.zip$ ]] && url="$u"; fi
    log "No gradlew found; using $(basename "$url")"
    curl -fsSL -o "$WORK/gradle.zip" "$url"
    unzip -q "$WORK/gradle.zip" -d "$WORK/gradle-dist"; (cd "$root" && "$(ls -d "$WORK"/gradle-dist/gradle-*)/bin/gradle" --no-daemon "$@")
  fi
}
pick_apk() { find "$1" -path '*/outputs/apk/*' -name '*.apk' -path '*release*' | awk '{print length, $0}' | sort -n | head -1 | cut -d' ' -f2-; }
gradle_release() {
  local root="$1"; [[ -f "$root/local.properties" ]] || echo "sdk.dir=$SDK" > "$root/local.properties"
  gradle_cmd "$root" assembleRelease
  BUILT="$(pick_apk "$root")"; [[ -n "$BUILT" ]] || { echo "Gradle finished but no release APK was found" >&2; exit 1; }
}
wrap_web() {
  local web; web="$(cd "$1" && pwd)"; local name="${APP_NAME:-My App}"
  local slug; slug="$(echo "$name" | tr 'A-Z' 'a-z' | tr -cd 'a-z0-9' | cut -c1-20)"; [[ "$slug" =~ ^[a-z] ]] || slug="app$slug"
  local appid="${APP_PACKAGE:-com.lifeos.$slug}"
  log "Wrapping web app with Capacitor as $appid"
  local cap="$WORK/cap"; mkdir -p "$cap"; cp -r "$web" "$cap/www"
  (cd "$cap" && npm init -y >/dev/null && npm install --no-audit --no-fund @capacitor/core@6 @capacitor/cli@6 @capacitor/android@6 >/dev/null \
    && node -e 'require("fs").writeFileSync("capacitor.config.json",JSON.stringify({appId:process.argv[1],appName:process.argv[2],webDir:"www"},null,2))' "$appid" "$name" \
    && npx cap add android && npx cap sync android)
  gradle_release "$cap/android"
}

BUILT=""
case "$TYPE" in
  flutter)
    command -v flutter >/dev/null || { log "Installing Flutter"; git clone -q --depth 1 -b stable https://github.com/flutter/flutter.git "$WORK/flutter"; export PATH="$WORK/flutter/bin:$PATH"; }
    flutter --version; flutter pub get
    [[ -d android ]] || flutter create --platforms=android .
    flutter build apk --release
    BUILT="build/app/outputs/flutter-apk/app-release.apk";;
  capacitor)
    npm_install
    if has_script build; then npm run build; fi
    [[ -d android ]] || npx cap add android
    npx cap sync android
    gradle_release android;;
  cordova)
    npm_install || true
    if command -v ionic >/dev/null || has_dep @ionic/cli; then :; fi
    npx --yes cordova@12 platform add android || true
    npx --yes cordova@12 build android --release -- --packageType=apk
    BUILT="$(pick_apk platforms/android)";;
  react-native)
    npm_install
    if has_dep expo && [[ ! -f android/gradlew ]]; then npx expo prebuild --platform android --no-install; fi
    gradle_release android;;
  gradle) gradle_release "$(find_gradle_root)";;
  script)
    s="$(find_script)"; chmod +x "$s"
    export SIGNING_KEYSTORE="$KS_FILE" SIGNING_STORE_PASSWORD="$KS_STORE_PASS" SIGNING_KEY_ALIAS="$KS_ALIAS" SIGNING_KEY_PASSWORD="$KS_KEY_PASS"
    bash "$s"
    unset SIGNING_KEYSTORE SIGNING_STORE_PASSWORD SIGNING_KEY_ALIAS SIGNING_KEY_PASSWORD
    BUILT="$(find . -name '*.apk' -newer "$s" -not -path '*/build/*' | head -1)"
    [[ -n "$BUILT" ]] || BUILT="$(find . -name '*.apk' | head -1)";;
  web-build)
    npm_install; npm run build
    wrap_web "$(find_web_root)";;
  web) wrap_web "$(find_web_root)";;
esac
[[ -f "$BUILT" ]] || { echo "Build finished but no APK was found" >&2; exit 1; }
log "Built $BUILT"

BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
log "Signing with $(basename "$BT") build tools"
"$BT/zipalign" -f -p 4 "$BUILT" "$WORK/aligned.apk"
"$BT/apksigner" sign --ks "$KS_FILE" --ks-key-alias "$KS_ALIAS" --ks-pass env:KS_STORE_PASS --key-pass env:KS_KEY_PASS --out "$OUT_APK" "$WORK/aligned.apk"
"$BT/apksigner" verify "$OUT_APK"
CERT="$("$BT/apksigner" verify --print-certs "$OUT_APK" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)"
meta cert_sha256 "$CERT"
VN="$("$BT/aapt2" dump badging "$OUT_APK" 2>/dev/null | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1 || true)"
meta version_name "$VN"
log "Signed APK ready ($(du -h "$OUT_APK" | cut -f1)), certificate SHA-256 $CERT"
rm -rf "$WORK"
