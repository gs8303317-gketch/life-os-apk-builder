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
TOOLS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
meta() { [[ -n "${OUT_META:-}" ]] && printf '%s=%q\n' "$1" "$2" >> "$OUT_META" || true; }
log() { echo "==> $*"; }

log "Unpacking source"
python3 - "$SRC_ZIP" "$SRC" <<'PY'
import sys, zipfile, os, stat
import shutil
z = zipfile.ZipFile(sys.argv[1]); dest = os.path.realpath(sys.argv[2])
# The only size limit is the build machine's disk: the unpacked files plus room for the build itself.
GB = 1024**3
unpacked = sum(i.file_size for i in z.infolist())
free = shutil.disk_usage(dest).free + (os.path.getsize(sys.argv[1]) if os.environ.get("LIFEOS_DELETE_ZIP") else 0)
need = unpacked + max(4 * GB, unpacked)
print(f"==> Project unpacks to {unpacked / GB:.2f} GB; {free / GB:.1f} GB free on the build machine")
if need > free:
    raise SystemExit(f"==> TOO BIG: This project needs about {need / GB:.1f} GB of space to build (its files unpack to {unpacked / GB:.1f} GB), but the build machine has {free / GB:.1f} GB. Remove files the app does not need (for example build folders, node_modules or large videos) and try again.")
for i in z.infolist():
    p = os.path.realpath(os.path.join(dest, i.filename))
    if not p.startswith(dest + os.sep) and p != dest: raise SystemExit(f"Unsafe path in zip: {i.filename}")
    if stat.S_ISLNK(i.external_attr >> 16): continue
    z.extract(i, dest)
    mode = (i.external_attr >> 16) & 0o777
    if mode and not i.is_dir(): os.chmod(p, mode | 0o600)
PY
# On the builder the downloaded zip is no longer needed once unpacked; free its space.
[[ -n "${LIFEOS_DELETE_ZIP:-}" ]] && rm -f "$SRC_ZIP"
rm -rf "$SRC/__MACOSX"
# Descend through single wrapper folders.
while true; do
  mapfile -t entries < <(find "$SRC" -mindepth 1 -maxdepth 1 ! -name '.DS_Store')
  [[ ${#entries[@]} -eq 1 && -d "${entries[0]}" ]] || break
  SRC="${entries[0]}"
done
cd "$SRC"
# Apps assembled from pasted code: add missing standard Gradle files (this temporary copy only).
if [[ -f .lifeos-paste.json ]]; then python3 "$TOOLS_DIR/scaffold.py" . || log "Could not create the standard files"; fi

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
if [[ -f .lifeos-webapp.json ]]; then TYPE=webapp
elif [[ -f pubspec.yaml ]]; then TYPE=flutter
elif has_dep @capacitor/android || ls capacitor.config.* >/dev/null 2>&1; then TYPE=capacitor
elif [[ -f config.xml ]] && grep -q 'cordova' config.xml package.json 2>/dev/null; then TYPE=cordova
elif has_dep react-native expo; then TYPE=react-native
elif find_gradle_root >/dev/null; then TYPE=gradle
elif find_script >/dev/null; then TYPE=script
elif [[ -f package.json ]] && has_script build && ! [[ -f dist/index.html || -f build/index.html ]]; then TYPE=web-build
elif find_web_root >/dev/null; then TYPE=web
else echo "Could not detect the project type. Supported: Gradle (Kotlin/Java), build_apk.sh script, Flutter, React Native/Expo, Capacitor, Cordova/Ionic, HTML/CSS/JS, React/Vite." >&2; exit 2; fi
export TYPE; log "Detected project type: $TYPE"; meta project_type "$TYPE"

# We sign every APK ourselves, so drop project signing configs of the built type (they usually need missing keys).
INIT_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/init.d"; mkdir -p "$INIT_DIR"
cat > "$INIT_DIR/lifeos-unsigned-release.gradle" <<'GR'
allprojects {
  pluginManager.withPlugin("com.android.application") {
    extensions.getByName("androidComponents").finalizeDsl { ext ->
      ["release", System.getenv("LIFEOS_BUILD_TYPE")].findAll { it }.unique().each { n ->
        def bt = ext.buildTypes.findByName(n)
        if (bt != null) bt.signingConfig = null
      }
    }
  }
}
GR
# Auto version: versionCode = max(project's own, last Life OS build + 1) so updates install over the old APK.
# Applied only to the build in memory (Gradle init script); the project files are not changed.
MIN_VC="${LIFEOS_MIN_VERSION_CODE:-1}"; [[ "$MIN_VC" =~ ^[0-9]{1,10}$ ]] || MIN_VC=1
cat > "$INIT_DIR/lifeos-version.gradle" <<GR
def lifeosMinCode = ${MIN_VC}
allprojects {
  pluginManager.withPlugin("com.android.application") {
    def bump = { ext ->
      def dc = ext.defaultConfig
      int code = Math.max((dc.versionCode ?: 1) as int, lifeosMinCode)
      ext.productFlavors.each { f -> if (f.versionCode != null) code = Math.max(code, f.versionCode as int) }
      dc.versionCode = code
      ext.productFlavors.each { f -> if (f.versionCode != null) f.versionCode = code }
      if (!dc.versionName) dc.versionName = "1.0"
      println "Life OS version: versionCode " + code + ", versionName " + dc.versionName
    }
    def ac = extensions.findByName("androidComponents")
    if (ac != null) ac.finalizeDsl { ext -> bump(ext) } else afterEvaluate { bump(extensions.getByName("android")) }
  }
}
GR
log "Version code for this build: at least $MIN_VC"
# Package id chosen in Life OS: applicationId set in memory for this build only.
if [[ "${LIFEOS_PACKAGE:-}" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ ]]; then
  cat > "$INIT_DIR/lifeos-package.gradle" <<GR
allprojects {
  pluginManager.withPlugin("com.android.application") {
    def setId = { ext -> ext.defaultConfig.applicationId = "${LIFEOS_PACKAGE}"; println "Life OS package id: ${LIFEOS_PACKAGE}" }
    def ac = extensions.findByName("androidComponents")
    if (ac != null) ac.finalizeDsl { ext -> setId(ext) } else afterEvaluate { setId(extensions.getByName("android")) }
  }
}
GR
  log "App details: package id $LIFEOS_PACKAGE (build copy only)"
fi
trap 'rm -f "$INIT_DIR/lifeos-unsigned-release.gradle" "$INIT_DIR/lifeos-mirrors.gradle" "$INIT_DIR/lifeos-version.gradle" "$INIT_DIR/lifeos-package.gradle"' EXIT

source "$TOOLS_DIR/toolchain.sh"
source "$TOOLS_DIR/selfheal.sh"
pick_apk() {   # $2: build type (default release, matched as before)
  local bt="${2:-release}" pat='*release*'; [[ "$bt" == release ]] || pat="*/$bt/*"
  find "$1" -path '*/outputs/apk/*' -name '*.apk' -path "$pat" | awk '{print length, $0}' | sort -n | head -1 | cut -d' ' -f2-
}
wrap_web() {
  local web; web="$(cd "$1" && pwd)"; local name="${APP_NAME:-My App}"
  local slug; slug="$(echo "$name" | tr 'A-Z' 'a-z' | tr -cd 'a-z0-9' | cut -c1-20)"; [[ "$slug" =~ ^[a-z] ]] || slug="app$slug"
  local appid="${LIFEOS_PACKAGE:-${APP_PACKAGE:-com.lifeos.$slug}}"
  log "Wrapping web app with Capacitor as $appid"
  local cap="$WORK/cap"; mkdir -p "$cap"; cp -r "$web" "$cap/www"
  local cfg="${WEBAPP_CONFIG:-}"; [[ -n "$cfg" ]] && rm -f "$cap/www/.lifeos-webapp.json"
  local bg=""; [[ -n "$cfg" ]] && bg="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1])).get("background",""))' "$cfg")"
  (cd "$cap" && npm init -y >/dev/null && net_retry npm install --no-audit --no-fund @capacitor/core@6 @capacitor/cli@6 @capacitor/android@6 >/dev/null \
    && node -e 'const c={appId:process.argv[1],appName:process.argv[2],webDir:"www"};if(/^#[0-9a-f]{6}$/i.test(process.argv[3]||""))c.backgroundColor=process.argv[3];require("fs").writeFileSync("capacitor.config.json",JSON.stringify(c,null,2))' "$appid" "$name" "$bg" \
    && npx cap add android && npx cap sync android)
  if [[ -n "$cfg" ]]; then python3 "$TOOLS_DIR/webapp.py" "$cap/android" "$cfg"; fi
  GENERATED_ANDROID=1 gradle_release "$cap/android"
}

BUILT=""
case "$TYPE" in
  flutter) build_flutter;;
  capacitor) build_capacitor;;
  cordova) build_cordova;;
  react-native) build_react_native;;
  gradle) gradle_release "$(find_gradle_root)";;
  script)
    s="$(find_script)"; chmod +x "$s"
    export SIGNING_KEYSTORE="$KS_FILE" SIGNING_STORE_PASSWORD="$KS_STORE_PASS" SIGNING_KEY_ALIAS="$KS_ALIAS" SIGNING_KEY_PASSWORD="$KS_KEY_PASS"
    bash "$s"
    unset SIGNING_KEYSTORE SIGNING_STORE_PASSWORD SIGNING_KEY_ALIAS SIGNING_KEY_PASSWORD
    BUILT="$(find . -name '*.apk' -newer "$s" -not -path '*/build/*' | head -1)"
    [[ -n "$BUILT" ]] || BUILT="$(find . -name '*.apk' | head -1)";;
  web-build)
    use_project_node; js_install; js_build
    wrap_web "$(find_web_root)";;
  web) wrap_web "$(find_web_root)";;
  webapp)
    cp .lifeos-webapp.json "$WORK/webapp.json"
    log "Packaging the live web app (all files bundled for offline use)"
    WEBAPP_CONFIG="$WORK/webapp.json" wrap_web .;;
esac
[[ -f "$BUILT" ]] || { echo "Build finished but no APK was found" >&2; exit 1; }
log "Built $BUILT"

BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
# Projects that set the version outside Gradle (custom scripts): raise versionCode in the built APK itself.
VC0="$("$BT/aapt2" dump badging "$BUILT" 2>/dev/null | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -1 || true)"
if [[ -n "$VC0" && "$VC0" -lt "$MIN_VC" ]]; then
  log "Raising versionCode from $VC0 to $MIN_VC so this APK installs over the previous one"
  python3 "$TOOLS_DIR/set_version_code.py" "$BUILT" "$WORK/versioned.apk" "$MIN_VC" && BUILT="$WORK/versioned.apk"
fi
log "Signing with $(basename "$BT") build tools"
"$BT/zipalign" -f -p 4 "$BUILT" "$WORK/aligned.apk"
"$BT/apksigner" sign --ks "$KS_FILE" --ks-key-alias "$KS_ALIAS" --ks-pass env:KS_STORE_PASS --key-pass env:KS_KEY_PASS --out "$OUT_APK" "$WORK/aligned.apk"
"$BT/apksigner" verify "$OUT_APK"
CERT="$("$BT/apksigner" verify --print-certs "$OUT_APK" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)"
meta cert_sha256 "$CERT"
VN="$("$BT/aapt2" dump badging "$OUT_APK" 2>/dev/null | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1 || true)"
meta version_name "$VN"
VC="$("$BT/aapt2" dump badging "$OUT_APK" 2>/dev/null | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -1 || true)"
meta version_code "$VC"
[[ -n "$VC" && "$VC" -lt "$MIN_VC" ]] && log "Note: versionCode $VC is lower than $MIN_VC, so it may not install over the previous APK."
log "Signed APK ready ($(du -h "$OUT_APK" | cut -f1)), certificate SHA-256 $CERT"
rm -rf "$WORK"
