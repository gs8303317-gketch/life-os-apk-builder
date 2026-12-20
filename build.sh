#!/usr/bin/env bash
# Detects an Android project type in a source archive and builds an UNSIGNED release APK.
# Signing happens afterwards in sign.sh, in a separate job: the app's key is never on the machine
# that runs the project's own build code.
# Usage: build.sh <source archive: .zip, .tar.gz, .7z or .rar> <out-unsigned.apk>
# Env: APP_NAME, LIFEOS_MIN_VERSION_CODE, LIFEOS_PACKAGE, LIFEOS_LABEL, LIFEOS_ICON (optional), ANDROID_SDK_ROOT, JAVA_HOME
# Writes facts about the build to $OUT_META (plain key=value lines) when set.
set -euo pipefail
SRC_ZIP="$1"; OUT_APK="$2"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"; [[ -d "$SDK" ]] || { echo "Android SDK not found" >&2; exit 1; }
export ANDROID_SDK_ROOT="$SDK" ANDROID_HOME="$SDK"
# Deterministic workspace path improves Gradle build-cache hit rates in CI; use mktemp locally.
if [[ -n "${RUNNER_TEMP:-}" ]]; then
  WORK="$RUNNER_TEMP/lifeos-work"
  rm -rf "$WORK"
  SRC="$WORK/src"; mkdir -p "$SRC"
else
  WORK="$(mktemp -d "${TMPDIR:-/tmp}/lifeos-work.XXXXXX")"
  SRC="$WORK/src"; mkdir -p "$SRC"
fi
TOOLS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
meta() { [[ -n "${OUT_META:-}" ]] && printf '%s=%s\n' "$1" "$(tr '\n\r' '  ' <<<"$2" | sed 's/ *$//')" >> "$OUT_META" || true; }
log() { echo "==> $*"; }

log "Unpacking source"
# The project file can be .zip, .tar.gz/.tgz (or plain .tar), .7z or .rar; the format is read from the
# file's first bytes, not its name (Life OS stores every upload as source.zip).
python3 - "$SRC_ZIP" "$SRC" <<'PY'
import os, shutil, stat, subprocess, sys, tarfile, zipfile
src, dest = sys.argv[1], os.path.realpath(sys.argv[2])
GB = 1024**3
with open(src, "rb") as f: head = f.read(8)

def inside(path):
    p = os.path.realpath(os.path.join(dest, path))
    return p == dest or p.startswith(dest + os.sep)

def check_space(unpacked):
    # The only size limit is the build machine's disk: the unpacked files plus room for the build itself.
    free = shutil.disk_usage(dest).free + (os.path.getsize(src) if os.environ.get("LIFEOS_DELETE_ZIP") else 0)
    need = unpacked + max(4 * GB, unpacked)
    print(f"==> Project unpacks to {unpacked / GB:.2f} GB; {free / GB:.1f} GB free on the build machine")
    if need > free:
        raise SystemExit(f"==> TOO BIG: This project needs about {need / GB:.1f} GB of space to build (its files unpack to {unpacked / GB:.1f} GB), but the build machine has {free / GB:.1f} GB. Remove files the app does not need (for example build folders, node_modules or large videos) and try again.")

def unpack_zip():
    with zipfile.ZipFile(src) as z:
        check_space(sum(i.file_size for i in z.infolist()))
        for i in z.infolist():
            if not inside(i.filename): raise SystemExit(f"Unsafe path in zip: {i.filename}")
            if stat.S_ISLNK(i.external_attr >> 16): continue
            z.extract(i, dest)
            mode = (i.external_attr >> 16) & 0o777
            if mode and not i.is_dir(): os.chmod(os.path.join(dest, i.filename), mode | 0o600)

def unpack_tar():
    with tarfile.open(src, "r:*") as t:
        members = [m for m in t.getmembers() if m.isfile() or m.isdir()]  # links and devices are skipped, like in zips
        check_space(sum(m.size for m in members))
        for m in members:
            if not inside(m.name): raise SystemExit(f"Unsafe path in archive: {m.name}")
            m.mode = (m.mode | 0o600) & 0o777 if m.isfile() else 0o755
            try: t.extract(m, dest, set_attrs=m.isfile(), filter="data")
            except TypeError: t.extract(m, dest, set_attrs=m.isfile())

def unpack_7z(kind):
    tool = next((t for t in ("7zz", "7z", "7za") if shutil.which(t)), None)
    if not tool: raise SystemExit(f"==> UNSUPPORTED ARCHIVE: The build machine cannot open .{kind} files. Upload the project as a .zip instead.")
    # -p stops a password prompt: password-protected archives fail with a clear message instead of waiting.
    run = lambda *a: subprocess.run([tool, *a, "-pLIFEOS-NO-PASSWORD", "-bd", "--", src], stdin=subprocess.DEVNULL, capture_output=True, text=True)
    locked = lambda r: "wrong password" in (r.stderr + r.stdout).lower()
    listing = run("l", "-slt", "-ba")
    if listing.returncode != 0:
        if locked(listing): raise SystemExit("==> PASSWORD ARCHIVE: This archive is password-protected. Upload it without a password.")
        raise SystemExit(f"==> BAD ARCHIVE: The .{kind} file could not be read. It may be damaged; create it again or upload a .zip.")
    entries = []
    cur = {}
    for line in listing.stdout.splitlines() + [""]:
        if not line.strip():
            if cur:
                entries.append(cur)
                cur = {}
        elif " = " in line:
            k, v = line.split(" = ", 1)
            cur[k.strip()] = v.strip()
    unsafe_links = []
    total_size = 0
    for e in entries:
        path = e.get("Path", "")
        if path and not inside(path):
            raise SystemExit(f"Unsafe path in archive: {path}")
        mode = e.get("Mode", "")
        attrs = e.get("Attributes", "")
        if mode.startswith("l") or attrs.startswith("l") or e.get("Symbolic Link"):
            unsafe_links.append(path)
        sz = e.get("Size", "")
        if sz.isdigit():
            total_size += int(sz)
    if unsafe_links:
        raise SystemExit(f"==> UNSAFE ARCHIVE: Archive contains symbolic links ({unsafe_links[0]}). Remove symlinks and upload again.")
    check_space(total_size)
    out = run("x", "-y", f"-o{dest}")
    errors = [l for l in (out.stderr + out.stdout).splitlines() if l.startswith("ERROR:")]
    # 7-Zip refuses links that point outside the project and leaves an empty file in their place: remove it.
    ignored = [l.split(" : ", 2)[1] for l in errors if "Dangerous link path was ignored" in l and l.count(" : ") >= 2]
    if out.returncode != 0 and (locked(out) or len(ignored) != len(errors) or not errors):
        if locked(out): raise SystemExit("==> PASSWORD ARCHIVE: This archive is password-protected. Upload it without a password.")
        raise SystemExit(f"==> BAD ARCHIVE: The .{kind} file could not be unpacked. It may be damaged; create it again or upload a .zip.")
    for rel in ignored:
        p = os.path.join(dest, rel)
        if inside(rel) and os.path.isfile(p) and not os.path.islink(p) and os.path.getsize(p) == 0: os.unlink(p)
    # Same rules as zips: no links, nothing outside the project folder.
    for root, dirs, files in os.walk(dest):
        for n in dirs + files:
            p = os.path.join(root, n)
            if os.path.islink(p): os.unlink(p); dirs[:] = [d for d in dirs if d != n]
            elif not os.path.realpath(p).startswith(dest + os.sep): raise SystemExit(f"Unsafe path in archive: {p}")

if head[:4] in (b"PK\x03\x04", b"PK\x05\x06"): unpack_zip()
elif head[:6] == b"7z\xbc\xaf\x27\x1c": unpack_7z("7z")
elif head[:6] == b"Rar!\x1a\x07": unpack_7z("rar")
elif head[:2] == b"\x1f\x8b": unpack_tar()
elif zipfile.is_zipfile(src): unpack_zip()
elif tarfile.is_tarfile(src): unpack_tar()
else: raise SystemExit("==> UNSUPPORTED ARCHIVE: The project file is not a .zip, .tar.gz, .7z or .rar archive.")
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

has_dep() { [[ -f package.json ]] && node -e 'const p=require("./package.json");const d={...p.dependencies,...p.devDependencies};process.exit(process.argv.slice(1).some(n=>n in d)?0:1)' "$@"; }
has_script() { [[ -f package.json ]] && node -e 'const p=require("./package.json");process.exit(p.scripts&&p.scripts[process.argv[1]]?0:1)' "$1"; }
find_gradle_root() {
  for d in . android app/android; do
    [[ -f "$d/gradlew" || -f "$d/settings.gradle" || -f "$d/settings.gradle.kts" || -f "$d/build.gradle" || -f "$d/build.gradle.kts" ]] && { echo "$d"; return; }
  done
  # Android project kept in a deeper subfolder (e.g. a repo with mobile/MyApp/): shallowest settings.gradle
  # whose folder builds an Android app.
  local f dir
  while IFS= read -r f; do
    dir="$(dirname "$f")"
    grep -rqs --include='*.gradle' --include='*.gradle.kts' --include='*.toml' 'com.android' "$dir" && { echo "$dir"; return; }
  done < <(find . -mindepth 2 -maxdepth 4 \( -name node_modules -o -name build -o -name .git \) -prune -o \( -name settings.gradle -o -name settings.gradle.kts \) -print 2>/dev/null | awk '{print gsub("/","/"), $0}' | sort -n | cut -d' ' -f2-)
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
    def ac = extensions.findByName("androidComponents")
    if (ac != null) ac.finalizeDsl { ext ->
      ["release", System.getenv("LIFEOS_BUILD_TYPE")].findAll { it }.unique().each { n ->
        def bt = ext.buildTypes.findByName(n)
        if (bt != null) {
          bt.signingConfig = null
          try { bt.vcsInfo.include = false } catch (Throwable ignored) {}
          try {
            if (bt.minifyEnabled) {
              def rawFast = (System.getenv("LIFEOS_FAST_R8") ?: "true").trim().toLowerCase()
              def fastR8Enabled = !["false", "0", "no", "off"].contains(rawFast)
              if (fastR8Enabled) {
                def workDir = System.getenv("LIFEOS_WORK_DIR") ?: System.getProperty("java.io.tmpdir")
                def fastR8 = new File(workDir, "lifeos-fast-r8.pro")
                fastR8.text = "-dontoptimize\n"
                bt.proguardFiles.add(fastR8)
                println "Life OS fast R8: -dontoptimize enabled for " + n
              } else {
                println "Life OS full R8: optimization enabled for " + n
              }
            }
          } catch (Throwable ignored) {}
        }
      }
      try { ext.lint.checkReleaseBuilds = false; ext.lint.abortOnError = false } catch (Throwable ignored) {}
      try { ext.dependenciesInfo.includeInApk = false; ext.dependenciesInfo.includeInBundle = false } catch (Throwable ignored) {}
    }
  }
}
GR
# Auto version: versionCode = max(project's own, last Life OS build + 1) so updates install over the old APK.
# Applied only to the build in memory (Gradle init script); the project files are not changed.
MIN_VC="${LIFEOS_MIN_VERSION_CODE:-1}"
if [[ ! "$MIN_VC" =~ ^[0-9]{1,10}$ ]] || (( 10#$MIN_VC < 1 || 10#$MIN_VC > 2147483647 )); then MIN_VC=1; fi
export LIFEOS_WORK_DIR="$WORK"
export LIFEOS_MIN_VERSION_CODE_SAFE="$MIN_VC"
cat > "$INIT_DIR/lifeos-version.gradle" <<'GR'
allprojects {
  pluginManager.withPlugin("com.android.application") {
    def ensureVersion = { ext ->
      def dc = ext.defaultConfig
      def minRaw = (System.getenv("LIFEOS_MIN_VERSION_CODE_SAFE") ?: "1").trim()
      int minCode = 1
      try { minCode = Integer.parseInt(minRaw) } catch (Throwable ignored) { minCode = 1 }
      if (minCode < 1) minCode = 1
      def cur = dc.versionCode
      if (cur == null || (cur as int) < minCode) dc.versionCode = minCode
      if (!dc.versionName) dc.versionName = "1.0"
    }
    def ac = extensions.findByName("androidComponents")
    if (ac != null) ac.finalizeDsl { ext -> ensureVersion(ext) } else afterEvaluate { ensureVersion(extensions.getByName("android")) }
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
trap 'rm -f "$INIT_DIR/lifeos-unsigned-release.gradle" "$INIT_DIR/lifeos-version.gradle" "$INIT_DIR/lifeos-package.gradle"; rm -rf "$WORK"' EXIT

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
    # Scripts that sign their own APK get a throwaway key for this build only; sign.sh then signs the
    # APK again with the app's real key, which replaces this signature.
    tmp_pass="$(head -c 18 /dev/urandom | base64 | tr -dc 'A-Za-z0-9')"
    keytool -genkeypair -keystore "$WORK/temp-key.p12" -storetype PKCS12 -alias temp -keyalg RSA -keysize 2048 -validity 2 \
      -storepass "$tmp_pass" -keypass "$tmp_pass" -dname "CN=Temporary build key" >/dev/null 2>&1
    log "build_apk.sh gets a temporary signing key; the APK is signed with the app's own key afterwards"
    SIGNING_KEYSTORE="$WORK/temp-key.p12" SIGNING_STORE_PASSWORD="$tmp_pass" SIGNING_KEY_ALIAS=temp SIGNING_KEY_PASSWORD="$tmp_pass" bash "$s"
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
VN="$("$BT/aapt2" dump badging "$BUILT" 2>/dev/null | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1 || true)"
meta version_name "$VN"
VC="$("$BT/aapt2" dump badging "$BUILT" 2>/dev/null | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -1 || true)"
meta version_code "$VC"
[[ -n "$VC" && "$VC" -lt "$MIN_VC" ]] && log "Note: versionCode $VC is lower than $MIN_VC, so it may not install over the previous APK."
cp "$BUILT" "$OUT_APK"
log "Unsigned APK ready ($(du -h "$OUT_APK" | cut -f1)); it is signed next, in a separate step"
rm -rf "$WORK"
