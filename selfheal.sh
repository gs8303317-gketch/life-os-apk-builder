# Sourced by build.sh. Builds the non-Gradle project types (npm/yarn/pnpm, Flutter, Expo/React Native,
# Capacitor, Cordova). Rule: only versions/config in the temporary copy are changed, never app code.
# Every attempt is logged; each fallback is used once.

STEP_LOG="$WORK/step.log"
TOTAL_ATTEMPTS=0
attempt_log() { log "ATTEMPT $1/$2 [$3]: $4"; (( $1 > 1 )) && TOTAL_ATTEMPTS=$((TOTAL_ATTEMPTS + 1)); meta extra_attempts "$TOTAL_ATTEMPTS"; }

# Runs a network command, retrying once after a pause (downloads, git clone).
net_retry() { "$@" && return 0; log >&2 "Network retry for: $1 (waiting 15s)"; sleep 15; "$@"; }

# Runs a command, keeps its output in STEP_LOG and on screen. Time-limited.
run_step() { local limit="$1"; shift; timeout --kill-after=30 "$limit" bash -c '"$@"' _ "$@" 2>&1 | tee "$STEP_LOG"; local rc=${PIPESTATUS[0]}; [[ $rc -eq 124 ]] && log "Step timed out after $limit"; return "$rc"; }

# ---- app-code detection for JS and Dart ------------------------------------
js_code_error() {
  grep -vE "node_modules/" "$STEP_LOG" > "$STEP_LOG.app" || true
  grep -qE "error TS[0-9]+:|SyntaxError: .*(src|app|components|pages|lib)/|Could not resolve \"\.{1,2}/|Can't resolve '\.{1,2}/|Unable to resolve module \.{1,2}/|Cannot find module '\.{1,2}/|is not exported by (src|\.)|Transform failed with [0-9]+ error|\[vite:esbuild\].*(src|app)/|ERROR in \./src/|Unexpected token .* \((src|app)/" "$STEP_LOG.app"
}
dart_code_error() { grep -qE "^(lib|test|bin)/[^:]+\.dart:[0-9]+:[0-9]+: Error:|^\s*error • .* • lib/" "$STEP_LOG"; }
code_stop() { log "STOP: the failure is in the app's own code. Life OS does not change app code, so it will not retry."; meta failure_kind code; return 1; }

# ---- Node -----------------------------------------------------------------
# Node version: the one the project asks for (.nvmrc, .node-version or package.json engines), else the runner's.
use_node() {   # switch to Node major $1 (downloaded once, cached)
  local want="$1"; [[ "$(node -v 2>/dev/null | tr -d v | cut -d. -f1)" == "$want" ]] && return 0
  local dir="$HOME/.cache/lifeos-node/$want"
  if [[ ! -x "$dir/bin/node" ]]; then
    # The tarball is checked against Node's published SHA-256 list before it is unpacked.
    local base="https://nodejs.org/dist/latest-v$want.x" sums tgz tmp
    sums="$(net_retry curl -fsSL "$base/SHASUMS256.txt" || true)"
    tgz="$(grep -oE "node-v$want\.[0-9]+\.[0-9]+-linux-x64\.tar\.xz" <<<"$sums" | head -1 || true)"
    [[ -n "$tgz" ]] || { log "Could not find Node $want"; return 1; }
    tmp="$(mktemp -d)"
    net_retry curl -fsSL -o "$tmp/$tgz" "$base/$tgz" && grep " $tgz\$" <<<"$sums" | (cd "$tmp" && sha256sum -c --quiet -) \
      || { rm -rf "$tmp"; log "Node $want download failed or did not match its published checksum"; return 1; }
    mkdir -p "$dir" && tar -xJf "$tmp/$tgz" -C "$dir" --strip-components=1; local rc=$?; rm -rf "$tmp"; (( rc == 0 )) || { rm -rf "$dir"; return 1; }
  fi
  export PATH="$dir/bin:$PATH"; hash -r; log "Node $(node -v)"
}
project_node() {
  local want=""
  [[ -f .nvmrc ]] && want="$(tr -d ' v\r\n' < .nvmrc)"
  [[ -z "$want" && -f .node-version ]] && want="$(tr -d ' v\r\n' < .node-version)"
  [[ -z "$want" && -f package.json ]] && want="$(node -e 'const e=(require("./package.json").engines||{}).node||"";const m=(e.match(/\d+/g)||[]).map(Number).filter(x=>x>=14&&x<=24);process.stdout.write(m.length?String(Math.max(...m)):"")' 2>/dev/null || true)"
  want="${want%%.*}"; [[ "$want" =~ ^[0-9]+$ ]] && echo "$want" || true
}
use_project_node() { local w; w="$(project_node)"; if [[ -n "$w" ]]; then log "Project asks for Node $w"; use_node "$w" || log "Could not get Node $w; using $(node -v)"; else log "Node $(node -v) (no version requested by the project)"; fi; }

# ---- package manager ------------------------------------------------------
pkg_manager() {
  local pm=""; [[ -f package.json ]] && pm="$(node -e 'process.stdout.write(((require("./package.json").packageManager)||"").split("@")[0])' 2>/dev/null || true)"
  [[ -n "$pm" ]] && { echo "$pm"; return; }
  if [[ -f pnpm-lock.yaml ]]; then echo pnpm; elif [[ -f yarn.lock ]]; then echo yarn; elif [[ -f bun.lockb || -f bun.lock ]]; then echo bun; else echo npm; fi
}
pm_cmd() {   # run the package manager, via corepack when declared
  local pm="$1"; shift
  case "$pm" in
    npm) npm "$@";;
    yarn|pnpm) if command -v corepack >/dev/null; then corepack enable >/dev/null 2>&1 || true; COREPACK_ENABLE_DOWNLOAD_PROMPT=0 corepack "$pm" "$@"; else npx --yes "$pm" "$@"; fi;;
    bun) npx --yes bun "$@";;
  esac
}
# Install: exact lockfile install, then a plain install, then npm with --legacy-peer-deps (peer conflicts).
js_install() {
  [[ -f package.json ]] || return 0
  local pm; pm="$(pkg_manager)"; log "Package manager: $pm"
  export npm_config_fund=false npm_config_audit=false npm_config_fetch_retries=5 npm_config_fetch_retry_mintimeout=10000 npm_config_fetch_retry_maxtimeout=120000
  local plans=() p
  case "$pm" in
    npm) [[ -f package-lock.json ]] && plans+=("npm ci"); plans+=("npm install");;
    yarn) plans+=("$pm install --frozen-lockfile" "$pm install");;
    pnpm) plans+=("$pm install --frozen-lockfile" "$pm install --no-frozen-lockfile");;
    bun) plans+=("bun install");;
  esac
  plans+=("npm install --legacy-peer-deps")
  local i=0 n=${#plans[@]}
  for p in "${plans[@]}"; do
    i=$((i+1)); attempt_log "$i" "$n" install "$p"
    [[ "$p" == npm\ install* && $i -gt 1 ]] && rm -rf node_modules
    local cmd=($p); [[ "${cmd[0]}" == npm ]] && cmd=(npm "${cmd[@]:1}") || cmd=(pm_cmd "${cmd[@]}")
    if run_step 25m "${cmd[@]}"; then return 0; fi
    if grep -qE "ENOSPC|no space left" "$STEP_LOG"; then free_disk; fi
    if grep -qE "ETIMEDOUT|ECONNRESET|EAI_AGAIN|socket hang up|503|502|429" "$STEP_LOG"; then log "Registry problem; waiting before the next attempt"; sleep 20; fi
  done
  log "STOP: dependencies could not be installed after $n attempts."; return 1
}

# Web build: one retry with more Node memory, one with the legacy OpenSSL provider. App errors stop.
js_build() {
  [[ -f package.json ]] && has_script build || return 0
  local pm; pm="$(pkg_manager)"; local i n=3
  for ((i=1; i<=n; i++)); do
    attempt_log "$i" "$n" "web build" "$pm run build"
    if run_step 30m pm_cmd_run "$pm"; then return 0; fi
    if js_code_error; then code_stop; return 1; fi
    if grep -qE "heap out of memory|JavaScript heap|Allocation failed" "$STEP_LOG" && [[ "${NODE_OPTIONS:-}" != *max-old-space* ]]; then log "Fix: more memory for Node (NODE_OPTIONS)"; export NODE_OPTIONS="${NODE_OPTIONS:-} --max-old-space-size=6144"; continue; fi
    if grep -qE "ERR_OSSL|digital envelope routines" "$STEP_LOG" && [[ "${NODE_OPTIONS:-}" != *openssl-legacy* ]]; then log "Fix: legacy OpenSSL provider for an older build tool (NODE_OPTIONS)"; export NODE_OPTIONS="${NODE_OPTIONS:-} --openssl-legacy-provider"; continue; fi
    break
  done
  log "STOP: the web build fails; see the log."; return 1
}
pm_cmd_run() { pm_cmd "$1" run build; }
export -f pm_cmd pm_cmd_run

# ---- disk -----------------------------------------------------------------
free_disk() {
  log "Fix: freeing disk space"; local d
  for d in /usr/share/dotnet /opt/ghc /usr/local/share/boost /usr/local/lib/android/sdk/system-images /opt/hostedtoolcache/CodeQL /usr/local/.ghcup; do [[ -d "$d" ]] && sudo -n rm -rf "$d" 2>/dev/null || true; done
  npm cache clean --force >/dev/null 2>&1 || true; df -h / | tail -1
}

# ---- Flutter --------------------------------------------------------------
use_flutter() {
  local v="$1"
  if [[ ! "$v" =~ ^[A-Za-z0-9][A-Za-z0-9._-]{0,40}$ || "$v" == *..* ]]; then
    log "Refusing unsafe Flutter version '$v'"
    return 1
  fi
  local dir="$HOME/.cache/lifeos-flutter/$v"
  if [[ ! -x "$dir/bin/flutter" ]]; then rm -rf "$dir"; net_retry git clone -q --depth 1 -b "$v" -- https://github.com/flutter/flutter.git "$dir" || { log "Flutter $v is not available"; return 1; }; fi
  export PATH="$dir/bin:$PATH"; hash -r; FLUTTER_VER="$v"
  flutter config --no-analytics >/dev/null 2>&1 || true
  log "Flutter $(flutter --version 2>/dev/null | head -1)"
}
# Dart 2 projects (pubspec SDK upper bound <3) use Flutter 3.7.12, the last Dart 2 release. Bounds that stop
# before Dart 2.19 are widened to <3.0.0 in the temporary copy; the code keeps its language version.
dart2_setup() {
  log "pubspec needs Dart 2; using Flutter 3.7.12 (last Dart 2 release)"
  use_flutter 3.7.12 || return 1
  if grep -qE "^\s*sdk:\s*['\"]?>=\s*[0-9.]+\s*<\s*2\.(1[0-8]|[0-9])\." pubspec.yaml; then
    sed -i -E "s/^(\s*sdk:\s*['\"]?>=\s*[0-9.]+)\s*<\s*[0-9.]+(['\"]?)/\1 <3.0.0\2/" pubspec.yaml
    log "Fix: pubspec allows only Dart older than 2.19; widening the SDK upper bound to <3.0.0 (temporary copy)"
  fi
}
pubspec_dart2() { grep -qE "^\s*sdk:\s*['\"]?>=\s*[0-9.]+\s*<\s*(2\.[0-9.]+|3\.0\.0)['\"]?\s*$" pubspec.yaml && ! grep -qE "^\s*sdk:\s*['\"]?>=\s*(2\.(1[2-9]|[2-9][0-9])|[3-9])" pubspec.yaml; }
build_flutter() {
  local want; want="$(flutter_version)"; log "Flutter version requested: $want"
  if [[ "$want" == stable ]] && pubspec_dart2; then dart2_setup || return 1; else use_flutter "$want" || return 1; fi
  accept_licenses; use_jdk 17; flutter config --jdk-dir="$JAVA_HOME" >/dev/null 2>&1 || true
  local i n=2 fixed=""
  for ((i=1; i<=n; i++)); do
    attempt_log "$i" "$n" flutter "pub get + build apk"
    if [[ ! -d android ]]; then
      log "No android/ folder; creating the Android platform files (temporary copy)"
      run_step 10m flutter create --platforms=android . || { rm -rf android; log "STOP: could not create the Android platform files."; return 1; }
    fi
    printf 'sdk.dir=%s\nflutter.sdk=%s\n' "$SDK" "$(dirname "$(dirname "$(command -v flutter)")")" > android/local.properties
    if ! run_step 15m flutter pub get; then
      # Dependencies that still need Dart 2 (found only by pub's version solver): switch to Flutter 3.7.12 once.
      if [[ -z "$fixed" && "$FLUTTER_VER" != 3.7.12 ]] && grep -qE "version solving failed|requires SDK version|The current Dart SDK" "$STEP_LOG" && grep -qE "<3\.0\.0|<2\.[0-9]+|null safety" "$STEP_LOG"; then
        fixed=dart2; dart2_setup || return 1; rm -rf android/local.properties; continue; fi
      log "STOP: Flutter dependencies could not be resolved; see the log."; return 1
    fi
    if run_step 40m flutter build apk --release; then BUILT="build/app/outputs/flutter-apk/app-release.apk"; return 0; fi
    if dart_code_error; then code_stop; return 1; fi
    [[ -z "$fixed" ]] || break
    if grep -qE "licen[cs]e|Failed to install the following Android SDK packages|Failed to find (target|Platform)|NDK .*(not|did not have|is not installed)|No version of NDK matched" "$STEP_LOG"; then
      fixed=sdk; accept_licenses
      for v in $(grep -oE "platforms;android-[0-9]+|build-tools;[0-9.]+" "$STEP_LOG" | sort -u); do ensure_sdk_package "$v"; done
      local nv; nv="$(grep -oE "[0-9]{2}\.[0-9]+\.[0-9]{7,}" "$STEP_LOG" | sort -V | tail -1 || true)"; [[ -n "$nv" ]] && ensure_sdk_package "ndk;$nv"
      log "Fix: Android SDK/NDK packages and licences"; continue; fi
    break
  done
  log "STOP: the Flutter build fails; see the log."; return 1
}

# ---- React Native / Expo --------------------------------------------------
build_react_native() {
  use_project_node; js_install || return 1
  if has_dep expo && [[ ! -f android/gradlew ]]; then
    attempt_log 1 2 expo "prebuild"
    if ! run_step 15m npx --yes expo prebuild --platform android --no-install; then
      if js_code_error; then code_stop; return 1; fi
      attempt_log 2 2 expo "prebuild --clean"
      run_step 15m npx --yes expo prebuild --platform android --no-install --clean || { log "STOP: expo prebuild fails; see the log."; return 1; }
    fi
    export GENERATED_ANDROID=1
  fi
  [[ -d android ]] || { log "STOP: no android/ folder after setup."; return 1; }
  gradle_release android || { grep -qE "Unable to resolve module \.{1,2}/|SyntaxError: .*(src|app)/" "$WORK/gradle.log" && code_stop; return 1; }
}

# ---- Capacitor / Ionic ----------------------------------------------------
build_capacitor() {
  use_project_node; js_install || return 1
  js_build || return 1
  local core; core="$(node -e 'try{process.stdout.write(require("@capacitor/core/package.json").version.split(".")[0])}catch{}' 2>/dev/null || true)"
  if ! node -e 'require.resolve("@capacitor/android/package.json")' >/dev/null 2>&1; then
    log "Fix: installing @capacitor/android@${core:-6} to match @capacitor/core (temporary copy)"; run_step 10m npm install --no-save --legacy-peer-deps "@capacitor/android@${core:-6}" "@capacitor/cli@${core:-6}" || true
  fi
  [[ -d android ]] || run_step 10m npx cap add android || { log "STOP: Capacitor could not add the Android platform; see the log."; return 1; }
  run_step 10m npx cap sync android || { log "STOP: Capacitor sync fails; check webDir in capacitor.config and the web build output."; return 1; }
  gradle_release android
}

# ---- Cordova / Ionic Cordova ----------------------------------------------
build_cordova() {
  use_project_node; js_install || true
  js_build || return 1
  local v; v="$(node -e 'const p=require("./package.json");const v=({...p.dependencies,...p.devDependencies})["cordova-android"]||"";process.stdout.write((v.match(/\d+/)||[""])[0])' 2>/dev/null || true)"; v="${v:-13}"
  log "cordova-android@$v"
  if (( v <= 10 )); then use_jdk 11; else use_jdk 17; fi
  rm -rf platforms/android
  run_step 10m npx --yes cordova@12 platform add "android@$v" --nosave || { log "STOP: cordova platform add android@$v fails; see the log."; return 1; }
  accept_licenses
  if run_step 40m npx --yes cordova@12 build android --release -- --packageType=apk; then BUILT="$(pick_apk platforms/android)"; [[ -n "$BUILT" ]] && return 0; fi
  if grep -qE "^.*\.java:[0-9]+: error:" "$STEP_LOG"; then code_stop; return 1; fi
  log "STOP: the Cordova build fails; see the log."; return 1
}
