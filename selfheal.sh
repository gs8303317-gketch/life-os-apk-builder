# Sourced by build.sh. Self-heal for non-Gradle steps (npm/yarn/pnpm, Flutter, Expo/RN, Capacitor, Cordova).
# Rule: only versions/config in the temporary copy are changed, never app logic. Every attempt is logged.

STEP_LOG="$WORK/step.log"
TOTAL_ATTEMPTS=0
attempt_log() { log "ATTEMPT $1/$2 [$3]: $4"; (( $1 > 1 )) && TOTAL_ATTEMPTS=$((TOTAL_ATTEMPTS + 1)); meta extra_attempts "$TOTAL_ATTEMPTS"; }

# Retry a network command with backoff (downloads, git clone).
net_retry() { local n=0; until "$@"; do n=$((n+1)); (( n >= 4 )) && return 1; log "Network retry $n for: $1 (waiting $((n*10))s)"; sleep $((n*10)); done; }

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
NODE_TRIED=" "
use_node() {   # switch to Node major $1 (downloads once, cached)
  local want="$1"; [[ "$(node -v 2>/dev/null | tr -d v | cut -d. -f1)" == "$want" ]] && return 0
  local dir="$HOME/.cache/lifeos-node/$want"
  if [[ ! -x "$dir/bin/node" ]]; then
    local tgz; tgz="$(net_retry curl -fsSL "https://nodejs.org/dist/latest-v$want.x/" | grep -oE "node-v$want\.[0-9]+\.[0-9]+-linux-x64\.tar\.xz" | head -1 || true)"
    [[ -n "$tgz" ]] || { log "Could not find Node $want"; return 1; }
    mkdir -p "$dir"; net_retry bash -c "curl -fsSL 'https://nodejs.org/dist/latest-v$want.x/$tgz' | tar -xJ -C '$dir' --strip-components=1" || return 1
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
use_project_node() { local w; w="$(project_node)"; if [[ -n "$w" ]]; then log "Project asks for Node $w"; use_node "$w" || true; NODE_TRIED+="$w "; else log "Node $(node -v) (no version requested by the project)"; NODE_TRIED+="$(node -v | tr -d v | cut -d. -f1) "; fi; }
next_node() { local v; for v in 20 22 18; do [[ "$NODE_TRIED" == *" $v "* ]] && continue; NODE_TRIED+="$v "; use_node "$v" && return 0; done; return 1; }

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
  plans+=("npm install --legacy-peer-deps" "clean+node npm install --legacy-peer-deps" "npm install --force")
  local i=0 n=${#plans[@]}
  for p in "${plans[@]}"; do
    i=$((i+1)); attempt_log "$i" "$n" install "$p"
    if [[ "$p" == clean+node* ]]; then log "Fix: clearing the npm cache and trying another Node version"; npm cache clean --force >/dev/null 2>&1 || true; rm -rf node_modules; next_node || true; p="${p#clean+node }"; fi
    [[ "$p" == npm\ install* && $i -gt 1 ]] && rm -rf node_modules
    local cmd=($p); [[ "${cmd[0]}" == npm ]] && cmd=(npm "${cmd[@]:1}") || cmd=(pm_cmd "${cmd[@]}")
    if run_step 25m "${cmd[@]}"; then return 0; fi
    if grep -qE "ENOSPC|no space left" "$STEP_LOG"; then free_disk; fi
    if grep -qE "ETIMEDOUT|ECONNRESET|EAI_AGAIN|socket hang up|503|502|429" "$STEP_LOG"; then log "Fix: registry problem; waiting before the next attempt"; sleep 20; fi
  done
  log "STOP: dependencies could not be installed after $n attempts."; return 1
}

# npm run build with self-heal (memory, missing packages, Node version). App import/syntax errors stop.
js_build() {
  [[ -f package.json ]] && has_script build || return 0
  local pm; pm="$(pkg_manager)"; local i n=5
  for ((i=1; i<=n; i++)); do
    attempt_log "$i" "$n" "web build" "$pm run build"
    if run_step 30m pm_cmd_run "$pm"; then return 0; fi
    if js_code_error; then code_stop; return 1; fi
    local miss; miss="$(grep -oE "(Cannot find module|Could not resolve|Can't resolve|Failed to resolve import|Rollup failed to resolve import) ['\"][@a-zA-Z][^'\"./][^'\"]*['\"]" "$STEP_LOG" | grep -oE "['\"][^'\"]+['\"]" | tr -d "'\"" | sed -E 's#^(@[^/]+/[^/]+|[^@/][^/]*).*#\1#' | sort -u | head -5 || true)"
    if [[ -n "$miss" ]]; then log "Fix: installing packages the code imports but package.json does not list: $miss (temporary copy only)"; run_step 15m npm install --no-save --legacy-peer-deps $miss || true; continue; fi
    if grep -qE "heap out of memory|JavaScript heap|Allocation failed" "$STEP_LOG" && [[ "${NODE_OPTIONS:-}" != *max-old-space* ]]; then log "Fix: more memory for Node (NODE_OPTIONS)"; export NODE_OPTIONS="--max-old-space-size=6144"; continue; fi
    if grep -qE "ERR_OSSL|digital envelope routines|Unsupported engine|requires Node|Node\.js .* is not supported|SyntaxError: Unexpected token .*node_modules|ERR_REQUIRE_ESM|ERR_UNKNOWN_FILE_EXTENSION" "$STEP_LOG"; then
      grep -q ERR_OSSL "$STEP_LOG" && export NODE_OPTIONS="${NODE_OPTIONS:-} --openssl-legacy-provider"
      log "Fix: trying another Node version"; next_node && { rm -rf node_modules; js_install || return 1; continue; }
    fi
    if (( i == 1 )); then log "Fix: fresh dependency install"; rm -rf node_modules; js_install || return 1; continue; fi
    break
  done
  log "STOP: the web build still fails; see the log."; return 1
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
FLUTTER_TRIED=" "
use_flutter() {
  local v="$1" dir="$HOME/.cache/lifeos-flutter/$1"
  if [[ ! -x "$dir/bin/flutter" ]]; then rm -rf "$dir"; net_retry git clone -q --depth 1 -b "$v" https://github.com/flutter/flutter.git "$dir" || { log "Flutter $v is not available"; return 1; }; fi
  export PATH="$dir/bin:$PATH"; hash -r; FLUTTER_TRIED+="$v "
  flutter config --no-analytics >/dev/null 2>&1 || true
  log "Flutter $(flutter --version 2>/dev/null | head -1)"
}
next_flutter() { local v; for v in stable 3.27.4 3.24.5 3.19.6 3.16.9 3.7.12; do [[ "$FLUTTER_TRIED" == *" $v "* ]] && continue; use_flutter "$v" && return 0; done; return 1; }
bump_min_sdk() {
  local need="$1" f; f="$(ls android/app/build.gradle.kts android/app/build.gradle 2>/dev/null | head -1 || true)"; [[ -n "$f" ]] || return 1
  sed -i -E "s/(minSdk(Version)?\s*=?\s*)(flutter\.minSdkVersion|[0-9]+)/\1$need/" "$f"
  log "Fix: raising minSdk to $need because a plugin requires it ($(basename "$f"), temporary copy only)"
}
flutter_android_gradle_fix() {   # Gradle/AGP/JDK fixes inside android/
  local l="$STEP_LOG" v p=android/gradle/wrapper/gradle-wrapper.properties
  v="$(grep -oE 'Minimum supported Gradle version is [0-9]+(\.[0-9]+)*' "$l" | grep -oE '[0-9]+(\.[0-9]+)*$' | head -1 || true)"
  if [[ -n "$v" && -f "$p" ]]; then sed -i "s#distributionUrl=.*#distributionUrl=https\\\\://services.gradle.org/distributions/gradle-$v-all.zip#" "$p"; log "Fix: android/ Gradle wrapper set to $v"; return 0; fi
  if grep -qE "Unsupported class file major version|incompatible with Java|requires Java [0-9]+|Could not open .*class file" "$l"; then
    local agp; agp="$(agp_version android)"
    if [[ -n "$agp" ]] && ! ver_ge "$agp" 7.3 && [[ "$JDK_VER_FL" != 11 ]] && [[ -n "$(jdk_home 11)" ]]; then JDK_VER_FL=11; use_jdk 11; flutter config --jdk-dir="$JAVA_HOME" >/dev/null 2>&1 || true; return 0; fi
    if [[ -f "$p" ]] && [[ "$(applied_flag gradle-up)" != yes ]]; then
      local g; g="$(gradle_pick_for_agp "${agp:-8.1}")"; sed -i "s#distributionUrl=.*#distributionUrl=https\\\\://services.gradle.org/distributions/gradle-$g-all.zip#" "$p"; FLAGS+=" gradle-up"; log "Fix: android/ Gradle wrapper set to $g to match AGP ${agp:-?}"; return 0; fi
  fi
  return 1
}
FLAGS=" "; applied_flag() { [[ "$FLAGS" == *" $1"* ]] && echo yes || echo no; }

flutter_version_heal() {   # Dart/Flutter version mismatch with pubspec -> switch Flutter (returns 1 if not applicable)
  grep -qE "version solving failed|requires SDK version|The current Dart SDK|null safety|SDK version solving" "$STEP_LOG" || return 1
  if [[ "$FLUTTER_TRIED" == *" 3.7.12 " ]] && grep -qE "requires SDK version >=[0-9.]+ <2\.(1[0-8]|[0-9])\." "$STEP_LOG" && [[ "$(applied_flag dartcap)" == no ]]; then
    FLAGS+=" dartcap"; sed -i -E "s/^(\s*sdk:\s*['\"]?>=\s*[0-9.]+)\s*<\s*[0-9.]+(['\"]?)/\1 <3.0.0\2/" pubspec.yaml
    log "Fix: pubspec allows only Dart older than 2.12; widening the SDK upper bound to <3.0.0 (temporary copy). The code keeps its old language version."; return 0; fi
  if grep -qE "<3\.0\.0|<2\.[0-9]+|null safety" "$STEP_LOG" && [[ "$FLUTTER_TRIED" != *" 3.7.12 "* ]]; then log "Fix: pubspec needs Dart 2; using Flutter 3.7.12 (last Dart 2 release, temporary toolchain)"; use_flutter 3.7.12; return; fi
  log "Fix: the Dart/Flutter version does not match pubspec; trying another Flutter version"; next_flutter
}
build_flutter() {
  local want; want="$(flutter_version)"; log "Flutter version requested: $want"
  use_flutter "$want" || next_flutter || return 1
  accept_licenses; use_jdk 17; JDK_VER_FL=17; flutter config --jdk-dir="$JAVA_HOME" >/dev/null 2>&1 || true
  local i n=6
  for ((i=1; i<=n; i++)); do
    attempt_log "$i" "$n" flutter "pub get + build apk"
    if [[ ! -d android ]]; then
      log "No android/ folder; creating the Android platform files (temporary copy)"
      if ! run_step 10m flutter create --platforms=android .; then rm -rf android; flutter_version_heal && continue; break; fi
    fi
    printf 'sdk.dir=%s\nflutter.sdk=%s\n' "$SDK" "$(dirname "$(dirname "$(command -v flutter)")")" > android/local.properties
    if ! run_step 15m flutter pub get; then
      flutter_version_heal && continue
      log "Fix: repairing the pub cache"; flutter pub cache repair >/dev/null 2>&1 || true; continue
    fi
    if run_step 40m flutter build apk --release; then BUILT="build/app/outputs/flutter-apk/app-release.apk"; return 0; fi
    if dart_code_error; then code_stop; return 1; fi
    local need; need="$(grep -oE "(minSdkVersion|minSdk) ?[0-9]+ cannot be smaller than version [0-9]+|requires a minimum Android SDK version of [0-9]+|minSdkVersion [0-9]+ is required" "$STEP_LOG" | grep -oE '[0-9]+$' | sort -n | tail -1 || true)"
    if [[ -n "$need" && "$(applied_flag "minsdk$need")" == no ]]; then FLAGS+=" minsdk$need"; bump_min_sdk "$need" && continue; fi
    if grep -qE "NDK .*(not|did not have|is not installed)|ndkVersion|No version of NDK matched" "$STEP_LOG" && [[ "$(applied_flag ndk)" == no ]]; then
      FLAGS+=" ndk"; local nv; nv="$(grep -oE "[0-9]{2}\.[0-9]+\.[0-9]{7,}" "$STEP_LOG" | sort -V | tail -1 || true)"; [[ -n "$nv" ]] && ensure_sdk_package "ndk;$nv"; accept_licenses; log "Fix: NDK ${nv:-} installed"; continue; fi
    if grep -qE "licen[cs]e|Failed to install the following Android SDK packages|Failed to find (target|Platform)" "$STEP_LOG" && [[ "$(applied_flag sdk)" == no ]]; then
      FLAGS+=" sdk"; accept_licenses; for v in $(grep -oE "platforms;android-[0-9]+|build-tools;[0-9.]+" "$STEP_LOG" | sort -u); do ensure_sdk_package "$v"; done; log "Fix: Android SDK packages and licences"; continue; fi
    if flutter_android_gradle_fix; then continue; fi
    if grep -qE "Java heap space|OutOfMemoryError|thrashing|daemon disappeared" "$STEP_LOG" && [[ "$(applied_flag mem)" == no ]]; then FLAGS+=" mem"; printf '\norg.gradle.jvmargs=-Xmx5g -XX:MaxMetaspaceSize=1g\n' >> android/gradle.properties; log "Fix: more memory for Gradle"; continue; fi
    if grep -qE "v1 embedding|Build failed due to use of deleted Android v1 embedding|Plugin with id 'kotlin-android' not found|android/app/build.gradle.*(line|:[0-9]+)" "$STEP_LOG" && [[ "$(applied_flag regen)" == no ]]; then
      FLAGS+=" regen"; log "Fix: the android/ build files are too old for this Flutter; regenerating the Android platform files (temporary copy; Dart code untouched)"
      local keep_manifest=""; [[ -f android/app/src/main/AndroidManifest.xml ]] && keep_manifest="$(grep -oE 'package="[^"]+"' android/app/src/main/AndroidManifest.xml | head -1 || true)"
      mv android "$WORK/android.old"; local org; org="$(echo "$keep_manifest" | sed -E 's/package="(.*)\.[^.]+"/\1/')"
      flutter create --platforms=android ${org:+--org "$org"} . >/dev/null || true
      [[ -f android/local.properties ]] || printf 'sdk.dir=%s\n' "$SDK" > android/local.properties; continue; fi
    if [[ "$(applied_flag fver)" == no ]]; then FLAGS+=" fver"; log "Fix: trying another Flutter version"; next_flutter && { flutter clean >/dev/null 2>&1 || true; continue; }; fi
    break
  done
  log "STOP: Flutter build still fails after $i attempts."; return 1
}

# ---- React Native / Expo --------------------------------------------------
build_react_native() {
  use_project_node; js_install || return 1
  if has_dep expo && [[ ! -f android/gradlew ]]; then
    local i n=4
    for ((i=1; i<=n; i++)); do
      attempt_log "$i" "$n" expo "prebuild"
      if run_step 15m npx --yes expo prebuild --platform android --no-install $([[ $i -gt 1 ]] && echo --clean); then export GENERATED_ANDROID=1; break; fi
      if js_code_error; then code_stop; return 1; fi
      case $i in
        1) log "Fix: aligning expo packages to the SDK (npx expo install --fix, temporary copy)"; run_step 15m npx --yes expo install --fix -- --legacy-peer-deps || true;;
        2) log "Fix: another Node version"; next_node && { rm -rf node_modules; js_install || return 1; };;
        3) log "Fix: fresh install"; rm -rf node_modules android; js_install || return 1;;
        *) log "STOP: expo prebuild still fails."; return 1;;
      esac
    done
  fi
  [[ -d android ]] || { log "STOP: no android/ folder after setup."; return 1; }
  local round
  for round in 1 2 3; do
    if gradle_release android; then return 0; fi
    if grep -qE "Unable to resolve module \.{1,2}/|SyntaxError: .*(src|app)/" "$WORK/gradle.log"; then code_stop; return 1; fi
    grep -q "STOP: the failure is in the app's own code" "$WORK/gradle.log" 2>/dev/null && return 1
    [[ -n "${GENERATED_ANDROID:-}" ]] || return 1
    case $round in
      1) log "Fix: native project generated by Expo failed; aligning expo packages (npx expo install --fix) and regenerating android/ (temporary copy)"
         run_step 15m npx --yes expo install --fix -- --legacy-peer-deps || true
         run_step 15m npx --yes expo prebuild --platform android --no-install --clean || return 1;;
      2) log "Fix: another Node version, fresh install and regenerated android/"
         next_node || true; rm -rf node_modules android; js_install || return 1
         run_step 15m npx --yes expo prebuild --platform android --no-install --clean || return 1;;
      *) log "STOP: the Expo build still fails after regenerating the native project."; return 1;;
    esac
    APPLIED=" "; EXTRA_ARGS=""
  done
}

# ---- Capacitor / Ionic ----------------------------------------------------
build_capacitor() {
  use_project_node; js_install || return 1
  js_build || return 1
  local core; core="$(node -e 'try{process.stdout.write(require("@capacitor/core/package.json").version.split(".")[0])}catch{}' 2>/dev/null || true)"
  if ! node -e 'require.resolve("@capacitor/android/package.json")' >/dev/null 2>&1; then
    log "Fix: installing @capacitor/android@${core:-6} to match @capacitor/core (temporary copy)"; run_step 10m npm install --no-save --legacy-peer-deps "@capacitor/android@${core:-6}" "@capacitor/cli@${core:-6}" || true
  fi
  local i n=3
  for ((i=1; i<=n; i++)); do
    attempt_log "$i" "$n" capacitor "cap add/sync android"
    [[ -d android ]] || run_step 10m npx cap add android || true
    if run_step 10m npx cap sync android; then break; fi
    if grep -qE "webDir|Could not find the web assets directory" "$STEP_LOG"; then
      local w; w="$(find_web_root || true)"; [[ -n "$w" ]] && { log "Fix: pointing Capacitor at the built web folder $w (temporary copy)"; node -e 'const fs=require("fs");for(const f of ["capacitor.config.json"]){if(fs.existsSync(f)){const c=JSON.parse(fs.readFileSync(f));c.webDir=process.argv[1];fs.writeFileSync(f,JSON.stringify(c,null,2))}}' "$w"; sed -i -E "s#webDir:\s*['\"][^'\"]*['\"]#webDir: '$w'#" capacitor.config.ts capacitor.config.js 2>/dev/null || true; }; continue; fi
    log "Fix: removing and re-adding the android platform"; rm -rf android
    (( i == n )) && { log "STOP: Capacitor sync still fails."; return 1; }
  done
  gradle_release android
}

# ---- Cordova / Ionic Cordova ----------------------------------------------
build_cordova() {
  use_project_node; js_install || true
  js_build || return 1
  local cav; cav="$(node -e 'const p=require("./package.json");const v=({...p.dependencies,...p.devDependencies})["cordova-android"]||"";process.stdout.write((v.match(/\d+/)||[""])[0])' 2>/dev/null || true)"
  local plans=("${cav:-13}" 13 12) i=0 n=3 v
  for v in "${plans[@]}"; do
    i=$((i+1)); attempt_log "$i" "$n" cordova "cordova-android@$v"
    local cli=12; (( v >= 13 )) && cli=12
    if (( v <= 10 )); then use_jdk 11; else use_jdk 17; fi
    rm -rf platforms/android
    run_step 10m npx --yes "cordova@$cli" platform add "android@$v" --nosave || { log "Fix: platform add failed; trying another cordova-android version"; continue; }
    accept_licenses
    if run_step 40m npx --yes "cordova@$cli" build android --release -- --packageType=apk; then BUILT="$(pick_apk platforms/android)"; [[ -n "$BUILT" ]] && return 0; fi
    if grep -qE "^.*\.java:[0-9]+: error:" "$STEP_LOG"; then code_stop; return 1; fi
    if grep -qE "Java heap space|OutOfMemoryError|thrashing" "$STEP_LOG"; then export GRADLE_OPTS="-Xmx5g"; log "Fix: more memory for Gradle"; fi
  done
  log "STOP: Cordova build still fails."; return 1
}
