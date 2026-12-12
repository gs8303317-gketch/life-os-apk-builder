# Sourced by build.sh. Toolchain choice (Gradle/JDK/SDK/Flutter), Gradle build and its small retry policy.
# Requires: log, meta, WORK, SDK.

ver_ge() { [[ "$(printf '%s\n%s\n' "$2" "$1" | sort -V | head -1)" == "$2" ]]; }   # $1 >= $2
major() { echo "${1%%.*}"; }

# ---- detection ------------------------------------------------------------
agp_version() {
  grep -rhoE "(com\.android\.(application|library)['\"]?\)? version ['\"]?|com\.android\.tools\.build:gradle:|^(agp|androidGradlePlugin|android-gradle-plugin|androidGradle) *= *['\"])[0-9]+\.[0-9]+(\.[0-9]+)?" \
    --include='*.gradle' --include='*.gradle.kts' --include='*.toml' --include='*.properties' "$1" 2>/dev/null | grep -oE '[0-9]+\.[0-9]+(\.[0-9]+)?$' | sort -V | tail -1 || true
}
kotlin_version() {
  grep -rhoE "(org\.jetbrains\.kotlin\.(android|jvm|plugin\.compose)['\"]?\)? version ['\"]?|kotlin-gradle-plugin:|^kotlin *= *['\"]|kotlin_version *= *['\"])[0-9]+\.[0-9]+(\.[0-9]+)?" \
    --include='*.gradle' --include='*.gradle.kts' --include='*.toml' "$1" 2>/dev/null | grep -oE '[0-9]+\.[0-9]+(\.[0-9]+)?$' | sort -V | tail -1 || true
}
uses_kotlin() { grep -rqE "org\.jetbrains\.kotlin|kotlin\(\"android\"\)|kotlin-android" --include='*.gradle' --include='*.gradle.kts' --include='*.toml' "$1" 2>/dev/null; }
wrapper_version() { local p="$1/gradle/wrapper/gradle-wrapper.properties"; [[ -f "$p" ]] && sed -n 's/^distributionUrl=.*gradle-\([0-9.]*\)-\(bin\|all\)\.zip.*/\1/p' "$p" | head -1 || true; }
compile_sdk() {
  grep -rhoE "(compileSdk(Version)?\s*(=|\()?\s*|compileSdk(Version)? |release\()['\"]?(android-)?[0-9]{2}" --include='*.gradle' --include='*.gradle.kts' "$1" 2>/dev/null | grep -oE '[0-9]{2}$' | sort -n | tail -1 || true
}

# Gradle for projects without a wrapper: a well-tested patch release in the line compatible with their AGP.
gradle_pick_for_agp() {   # a well-tested patch release in the compatible line
  case "$1" in
    4.*|3.*) echo 6.9.4;; 7.0*|7.1*|7.2*|7.3*|7.4*) echo 7.6.4;;
    8.0*|8.1*) echo 8.0.2;; 8.2*) echo 8.2.1;; 8.3*) echo 8.4;; 8.4*) echo 8.6;; 8.5*|8.6*) echo 8.7;;
    8.7*) echo 8.9;; 8.8*) echo 8.10.2;; 8.9*|8.10*) echo 8.11.1;; 8.1[1-3]*) echo 8.14.3;;
    9.0*|9.1*) echo 9.1.0;; 9.*) echo 9.3.1;; *) echo 8.10.2;;
  esac
}
jdk_for() {   # $1 AGP, $2 Gradle
  local agp="$1" g="$2"
  if [[ -n "$agp" ]] && ! ver_ge "$agp" 7.0; then echo 11
  elif [[ -n "$g" ]] && ! ver_ge "$g" 7.3; then echo 11   # Gradle older than 7.3 cannot run on JDK 17
  elif [[ -n "$agp" ]] && ! ver_ge "$agp" 8.0; then ver_ge "$g" 7.3 && echo 17 || echo 11
  else echo 17; fi
}
jdk_home() {  # path of JDK N, or empty
  local v="JAVA_HOME_${1}_X64"
  if [[ -n "${!v:-}" && -d "${!v}" ]]; then echo "${!v}"; return; fi
  local d; for d in /usr/lib/jvm/temurin-"$1"* /usr/lib/jvm/java-"$1"-* /workspace/toolchain/jdk-"$1".*; do [[ -x "$d/bin/javac" ]] && { echo "$d"; return; }; done
}
use_jdk() {
  local h; h="$(jdk_home "$1")"
  if [[ -n "$h" ]]; then export JAVA_HOME="$h" PATH="$h/bin:$PATH"; log "JDK $1 ($h)"
  else log "JDK $1 is not installed here; using $(java -version 2>&1 | head -1)"; fi
}

# ---- Android SDK ----------------------------------------------------------
sdkmanager_bin() { ls "$SDK"/cmdline-tools/latest/bin/sdkmanager "$SDK"/cmdline-tools/*/bin/sdkmanager 2>/dev/null | head -1 || true; }
accept_licenses() { local s; s="$(sdkmanager_bin)"; [[ -n "$s" ]] && yes 2>/dev/null | "$s" --licenses >/dev/null 2>&1 || true; }
ensure_sdk_package() {
  local pkg="$1" dir="$SDK/${1//;//}"; [[ -d "$dir" ]] && return 0
  local s; s="$(sdkmanager_bin)"; [[ -n "$s" ]] || { log "sdkmanager not found; cannot install $pkg"; return 1; }
  log "Installing Android SDK package $pkg"; yes 2>/dev/null | "$s" --install "$pkg" >/dev/null 2>&1 || log "Could not install $pkg"
}

# ---- Gradle ---------------------------------------------------------------
gradle_dist() {   # download (cached) and print the gradle binary for version $1; the zip is checked against Gradle's SHA-256
  local v="$1" base="${GRADLE_USER_HOME:-$HOME/.gradle}/lifeos-dists"; mkdir -p "$base"
  [[ "$v" =~ ^[0-9]+(\.[0-9]+){1,2}(-rc-[0-9]+)?$ ]] || { log >&2 "Unknown Gradle version '$v'"; return 1; }
  if [[ ! -x "$base/gradle-$v/bin/gradle" ]]; then
    local url="https:""//services.gradle.org/distributions/gradle-$v-bin.zip" want
    want="$(net_retry curl -fsSL "$url.sha256" | tr -d ' \r\n')" && [[ "$want" =~ ^[0-9a-f]{64}$ ]] || { log >&2 "Could not get the checksum of Gradle $v"; return 1; }
    net_retry curl -fsSL -o "$base/gradle-$v.zip" "$url" >&2 || return 1
    echo "$want  $base/gradle-$v.zip" | sha256sum -c --quiet - >&2 || { rm -f "$base/gradle-$v.zip"; log >&2 "Gradle $v download did not match its published checksum"; return 1; }
    unzip -qo "$base/gradle-$v.zip" -d "$base" >&2 && rm -f "$base/gradle-$v.zip"
  fi
  echo "$base/gradle-$v/bin/gradle"
}

# True when the project's gradle-wrapper.jar matches Gradle's official published SHA-256.
# Verified checksums are cached locally so subsequent builds validate instantaneously.
wrapper_jar_official() {
  local jar="$1" wv="${2:-}" sum cache="$HOME/.cache/lifeos-wrapper-checksums.txt" want=""
  sum="$(sha256sum "$jar" | cut -d' ' -f1)"
  if [[ -f "$cache" ]] && grep -Fxq "$sum" "$cache" 2>/dev/null; then
    return 0
  fi
  if [[ -n "$wv" && "$wv" =~ ^[0-9]+(\.[0-9]+){1,2}(-rc-[0-9]+)?$ ]]; then
    want="$(curl -fsSL --connect-timeout 10 --max-time 15 "https:""//services.gradle.org/distributions/gradle-${wv}-wrapper.jar.sha256" 2>/dev/null | tr -d ' \r\n')" || want=""
    if [[ "$want" =~ ^[0-9a-f]{64}$ && "$want" == "$sum" ]]; then
      mkdir -p "$(dirname "$cache")"
      echo "$sum" >> "$cache"
      return 0
    fi
  fi
  return 1
}

# Inject default plugin versions (temp copy only) when the project applies plugins without any version.
inject_defaults() {
  local root="$1" agp="8.5.2" kt="1.9.24"
  local rootfile; rootfile="$(ls "$root"/build.gradle.kts "$root"/build.gradle 2>/dev/null | head -1)"
  [[ -n "$rootfile" ]] || { rootfile="$root/build.gradle"; : > "$rootfile"; }
  local kline=""; uses_kotlin "$root" && [[ -z "$(kotlin_version "$root")" ]] && kline="org.jetbrains.kotlin.android|$kt"
  local block
  if [[ "$rootfile" == *.kts ]]; then
    block="plugins {\n  id(\"com.android.application\") version \"$agp\" apply false\n${kline:+  id(\"org.jetbrains.kotlin.android\") version \"$kt\" apply false\n}}\n"
  else
    block="plugins {\n  id 'com.android.application' version '$agp' apply false\n${kline:+  id 'org.jetbrains.kotlin.android' version '$kt' apply false\n}}\n"
  fi
  if grep -q '^plugins *{' "$rootfile"; then
    # Add versions into the existing root plugins block.
    local add="  id(\"com.android.application\") version \"$agp\" apply false"; [[ "$rootfile" == *.kts ]] || add="  id 'com.android.application' version '$agp' apply false"
    sed -i "0,/^plugins *{/s//plugins {\n$add/" "$rootfile"
  else
    { printf "$block"; cat "$rootfile"; } > "$rootfile.new" && mv "$rootfile.new" "$rootfile"
  fi
  log >&2 "No Android Gradle Plugin version declared. Using default AGP $agp${kline:+ and Kotlin $kt} (added to a temporary copy of $(basename "$rootfile") only)"
  echo "$agp"
}

GRADLE_BIN=""; GRADLE_VER=""; JDK_VER=""; AGP=""
resolve_gradle() {
  local root="$1"
  AGP="$(agp_version "$root")"
  # Only plain native projects get default plugin versions; RN/Flutter/Capacitor/Cordova supply AGP via their own Gradle plugins.
  if [[ -z "$AGP" && "${TYPE:-gradle}" == gradle ]] && ! grep -rqE "com\.android\.tools\.build:gradle" --include='*.gradle' --include='*.gradle.kts' "$root" && grep -rqE "com\.android\.application|android\.application" --include='*.gradle' --include='*.gradle.kts' --include='*.toml' "$root"; then
    AGP="$(inject_defaults "$root" | tail -1)"
  fi
  local kt wv why; kt="$(kotlin_version "$root")"; wv="$(wrapper_version "$root")"
  # The project's own Gradle wrapper is always used. Without the wrapper jar, the version it names is
  # downloaded; without any wrapper, Gradle is matched to the project's AGP.
  local jar="$root/gradle/wrapper/gradle-wrapper.jar"
  if [[ -f "$root/gradlew" && -f "$jar" ]] && ! wrapper_jar_official "$jar" "$wv"; then
    log "The project's gradle-wrapper.jar is not an official Gradle release (or its checksum could not be checked); using official Gradle ${wv:-matched to AGP} instead"
    rm -f "$jar"
  fi
  if [[ -f "$root/gradlew" && -f "$jar" ]]; then
    chmod +x "$root/gradlew"; GRADLE_BIN="$root/gradlew"; GRADLE_VER="${wv:-wrapper}"; why="the project's Gradle wrapper (official jar)"
  else
    if [[ -n "$wv" ]]; then GRADLE_VER="$wv"; why="named by the project's wrapper settings (wrapper jar missing)"
    else GRADLE_VER="$(gradle_pick_for_agp "$AGP")"; why="no Gradle wrapper; matched to AGP ${AGP:-default}"; fi
    GRADLE_BIN="$(gradle_dist "$GRADLE_VER")" || { echo "ERROR: Could not download Gradle $GRADLE_VER" >&2; return 1; }
  fi
  JDK_VER="$(jdk_for "$AGP" "${wv:-$GRADLE_VER}")"
  if [[ -n "$kt" && -n "$AGP" ]] && ver_ge "$AGP" 8.0 && ! ver_ge "$kt" 1.8; then log "Warning: Kotlin $kt is very old for AGP $AGP; the build may fail. Kotlin 1.9 or newer is recommended."; fi
  log "Toolchain: AGP ${AGP:-unknown}, Kotlin ${kt:-none}, Gradle $GRADLE_VER ($why), JDK $JDK_VER"
  meta toolchain "AGP ${AGP:-?} · Gradle $GRADLE_VER · JDK $JDK_VER"
  return 0
}

prepare_sdk() {
  local root="$1" c; accept_licenses
  c="$(compile_sdk "$root")"
  if [[ -n "$c" ]]; then ensure_sdk_package "platforms;android-$c"; fi
  if grep -rqE "ndkVersion|externalNativeBuild" --include='*.gradle' --include='*.gradle.kts' "$root"; then log "Project uses the NDK; it is installed on demand by Gradle"; fi
}

run_gradle() {
  local root="$1"; shift
  (cd "$root" && "$GRADLE_BIN" --no-daemon --parallel --build-cache -Dorg.gradle.caching=true -Dorg.gradle.vfs.watch=false --stacktrace "$@") 2>&1 | tee "$WORK/gradle.log"
  return "${PIPESTATUS[0]}"
}

# Compiler errors in the app's own code: never retried, never "fixed" by the builder.
is_code_error() {
  if [[ -n "${GENERATED_ANDROID:-}" ]]; then
    # android/ was generated by the builder (expo prebuild / Capacitor wrap): errors there are setup problems, not app code.
    grep -vE "/android/|AAPT|resource linking" "$WORK/gradle.log" | grep -qE '^e: .+:[0-9]+:[0-9]+ |\.(java|kt):[0-9]+: error:|Unable to resolve module \.{1,2}/|SyntaxError: .*(src|app)/'
    return
  fi
  grep -qE '^e: .+:[0-9]+:[0-9]+ |\.(java|kt):[0-9]+: error:|\.dart:[0-9]+:[0-9]+: Error:|error TS[0-9]+:|AAPT: error:|Android resource linking failed|Unresolved reference|Compilation error\. See log' "$WORK/gradle.log"
}
APPLIED=" "
applied() { [[ "$APPLIED" == *" $1 "* ]]; }
mark() { APPLIED+="$1 "; }

# Dynamic optimal JVM args for Gradle (never lowers project's own -Xmx).
# ParallelGC + headless mode cuts Kotlin/KSP/R8 GC overhead and suppresses KSP AWT NPE noise.
optimal_jvmargs() {
  local root="$1" total_mb=7168 target_mb=4096 cur mx
  if [[ -r /proc/meminfo ]]; then
    total_mb="$(awk '/^MemTotal:/ {printf "%d", $2/1024}' /proc/meminfo 2>/dev/null || echo 7168)"
  fi
  if (( total_mb >= 12000 )); then target_mb=6144
  elif (( total_mb >= 6000 )); then target_mb=4096
  else target_mb=3072; fi
  cur="$(sed -n 's/^[[:space:]]*org\.gradle\.jvmargs[[:space:]]*=[[:space:]]*//p' "$root/gradle.properties" 2>/dev/null | tail -1)"
  mx="$(grep -oE -- '-Xmx[0-9]+[kKmMgG]?' <<<"$cur" | tail -1 | cut -c5-)"
  case "$mx" in *[gG]) mx=$(( ${mx%?} * 1024 ));; *[mM]) mx=${mx%?};; *[kK]) mx=$(( ${mx%?} / 1024 ));; ?*) mx=$(( mx / 1048576 ));; esac
  (( ${mx:-0} > target_mb )) && target_mb="$mx"
  cur="$(sed -E 's/(^| )(-X(mx[0-9]+[kKmMgG]?|X:MaxMetaspaceSize=[0-9]+[kKmMgG]?|X:[+-]Use[A-Za-z0-9]+GC)|-Djava\.awt\.headless=(true|false))//g' <<<"${cur:--Dfile.encoding=UTF-8}")"
  echo "-Xmx${target_mb}m -XX:MaxMetaspaceSize=1g -XX:+UseParallelGC -Djava.awt.headless=true $cur" | tr -s ' ' | sed 's/^ //; s/ $//'
}

optimal_kotlin_jvmargs() {
  local total_mb=7168 kmb=1536
  if [[ -r /proc/meminfo ]]; then
    total_mb="$(awk '/^MemTotal:/ {printf "%d", $2/1024}' /proc/meminfo 2>/dev/null || echo 7168)"
  fi
  if (( total_mb >= 12000 )); then kmb=3072
  elif (( total_mb >= 6000 )); then kmb=1536
  else kmb=1024; fi
  echo "-Xmx${kmb}m -XX:+UseParallelGC -Djava.awt.headless=true"
}

# More heap for the Gradle build JVM: the project's own org.gradle.jvmargs with -Xmx raised to at least 5 GB.
# Passed on the command line for one attempt; project files are not edited.
bigger_jvmargs() {
  local cur mx mb=5120; cur="$(sed -n 's/^[[:space:]]*org\.gradle\.jvmargs[[:space:]]*=[[:space:]]*//p' "$1/gradle.properties" 2>/dev/null | tail -1)"
  mx="$(grep -oE -- '-Xmx[0-9]+[kKmMgG]?' <<<"$cur" | tail -1 | cut -c5-)"
  case "$mx" in *[gG]) mx=$(( ${mx%?} * 1024 ));; *[mM]) mx=${mx%?};; *[kK]) mx=$(( ${mx%?} / 1024 ));; ?*) mx=$(( mx / 1048576 ));; esac
  (( ${mx:-0} > mb )) && mb="$mx"
  cur="$(sed -E 's/(^| )(-X(mx[0-9]+[kKmMgG]?|X:MaxMetaspaceSize=[0-9]+[kKmMgG]?|X:[+-]Use[A-Za-z0-9]+GC)|-Djava\.awt\.headless=(true|false))//g' <<<"${cur:--Dfile.encoding=UTF-8}")"
  echo "-Xmx${mb}m -XX:MaxMetaspaceSize=1g -XX:+UseParallelGC -Djava.awt.headless=true $cur" | tr -s ' ' | sed 's/^ //; s/ $//'
}
# Retry policy for setup failures (not app code). Each fix is used at most once:
# missing SDK packages/licences, one plain retry for network errors, more memory, and missing template
# colours in an android/ folder the builder generated itself. Anything else stops with Gradle's own message.
retry_fix() {
  local root="$1" l="$WORK/gradle.log" v
  if grep -qE "Failed to find (target with hash string|Platform SDK|Build Tools)|failed to find target|SDK location not found|not accepted the license|licen[cs]es? .*not.*accepted|NDK .*not (installed|configured)|CMake .*not found" "$l" && ! applied sdk; then
    mark sdk; log "Fix: installing missing Android SDK packages and accepting licences"; accept_licenses
    for v in $(grep -oE "android-[0-9]{2}" "$l" | sort -u); do ensure_sdk_package "platforms;$v"; done
    for v in $(grep -oE "Build Tools revision [0-9]+(\.[0-9]+)*" "$l" | grep -oE '[0-9]+(\.[0-9]+)*$' | sort -u); do ensure_sdk_package "build-tools;$v"; done
    for v in $(grep -oE "NDK .*[0-9]+\.[0-9]+\.[0-9]+" "$l" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | sort -u); do ensure_sdk_package "ndk;$v"; done
    echo "sdk.dir=$SDK" > "$root/local.properties"; return 0; fi
  if grep -qE 'Java heap space|GC overhead limit|Metaspace|OutOfMemoryError|Gradle build daemon disappeared|daemon disappeared unexpectedly|garbage collector is thrashing|Killed' "$l" && ! applied memory; then
    mark memory; JVMARGS="$(bigger_jvmargs "$root")"; KOTLIN_STRATEGY="in-process"; log "Fix: more memory for the Gradle build (org.gradle.jvmargs=$JVMARGS, kotlin=in-process)"; return 0; fi
  if grep -qE 'Could not (GET|HEAD|download)|Read timed out|Connect(ion)? timed out|Connection reset|Received status code (5[0-9]{2}|429)|Remote host terminated the handshake|Could not resolve all .* (because|for) .*(timed out|refused)' "$l" && ! applied network; then
    mark network; log "Fix: network error while downloading dependencies; retrying once"; sleep 15; return 0; fi
  # android/ generated by the builder (expo prebuild / web wrap) missing template colours, e.g. splashscreen_background.
  if [[ -n "${GENERATED_ANDROID:-}" ]] && grep -qE "resource color/[A-Za-z0-9_]+ .*not found" "$l" && ! applied colors; then
    mark colors; local vals="$root/app/src/main/res/values/colors.xml" c
    [[ -f "$vals" ]] || printf '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n' > "$vals"
    for c in $(grep -oE "resource color/[A-Za-z0-9_]+ " "$l" | awk -F/ '{print $2}' | sort -u); do
      grep -q "name=\"$c\"" "$vals" || sed -i "s#</resources>#  <color name=\"$c\">\#FFFFFF</color>\n</resources>#" "$vals"; done
    log "Fix: the generated native project is missing template colours; adding defaults to generated colors.xml (temporary copy)"; return 0; fi
  return 1
}

JVMARGS=""
KOTLIN_JVMARGS=""
KOTLIN_STRATEGY=""
# Optimized build type a project asks for itself. Only plain Gradle projects (not generated wrappers).
# Explicit opt-in only: a `lifeos.buildType` file or `lifeos.buildType=<name>` in gradle.properties,
# or a build type literally named "deliver" declared in the project's own Gradle files.
# The type must be declared in the project; minify/R8 settings always come from the project itself.
optimized_build_type() {
  local root="$1" hint="" f
  [[ "${TYPE:-}" == gradle && -z "${GENERATED_ANDROID:-}" ]] || return 0
  for f in "$root/lifeos.buildType" "$PWD/lifeos.buildType"; do
    [[ -f "$f" ]] && { hint="$(tr -d ' \t\r\n' < "$f")"; break; }
  done
  [[ -z "$hint" && -f "$root/gradle.properties" ]] && hint="$(sed -n 's/^[[:space:]]*lifeos\.buildType[[:space:]]*=[[:space:]]*\([A-Za-z0-9_]*\).*/\1/p' "$root/gradle.properties" | tail -1)"
  declares_type() {
    grep -rqE "(create|register|maybeCreate|getByName)\(['\"]$1['\"]\)|^[[:space:]]*$1[[:space:]]*\{" \
      --include='*.gradle' --include='*.gradle.kts' --exclude-dir=build --exclude-dir=.gradle "$root" 2>/dev/null
  }
  if [[ -n "$hint" ]]; then
    if [[ ! "$hint" =~ ^[a-z][A-Za-z0-9]{0,40}$ || "$hint" == release ]]; then [[ "$hint" == release ]] || log >&2 "Build type hint '$hint' is not a valid build type name; using release"; return 0; fi
    if [[ "$hint" == debug ]]; then log >&2 "Build type hint 'debug' ignored (debug builds are not for installing); using release"; return 0; fi
    if declares_type "$hint"; then echo "$hint"; else log >&2 "Build type hint '$hint' is not declared in the project; using release"; fi
    return 0
  fi
  declares_type deliver && echo deliver
  return 0
}

# Gradle build with the retry policy above. $1 root, $2 Gradle task.
gradle_attempts() {
  local root="$1" task="$2" attempt=1 max=3
  [[ -n "$JVMARGS" ]] || JVMARGS="$(optimal_jvmargs "$root")"
  [[ -n "$KOTLIN_JVMARGS" ]] || KOTLIN_JVMARGS="$(optimal_kotlin_jvmargs)"
  while true; do
    log "ATTEMPT $attempt/$max: $task, Gradle $GRADLE_VER, JDK $JDK_VER"
    local extra_args=("-Dorg.gradle.jvmargs=$JVMARGS")
    if [[ -n "$KOTLIN_STRATEGY" ]]; then
      extra_args+=("-Dkotlin.compiler.execution.strategy=$KOTLIN_STRATEGY")
    elif [[ -n "$KOTLIN_JVMARGS" ]]; then
      extra_args+=("-Dkotlin.daemon.jvmargs=$KOTLIN_JVMARGS")
    fi
    if run_gradle "$root" "$task" "${extra_args[@]}"; then break; fi
    meta attempts "$attempt"
    if is_code_error; then
      log "STOP: the failure is in the app's own code (compiler errors). The builder does not change app code, so it will not retry."; meta failure_kind code; return 2
    fi
    if (( attempt >= max )); then log "STOP: still failing after $attempt attempts."; return 1; fi
    if ! retry_fix "$root"; then log "STOP: no further automatic fix is known for this error."; return 1; fi
    attempt=$((attempt + 1))
  done
  meta attempts "$attempt"
}

gradle_release() {
  local root; root="$(cd "$1" && pwd)"
  [[ -f "$root/local.properties" ]] || echo "sdk.dir=$SDK" > "$root/local.properties"
  python3 "$TOOLS_DIR/preflight.py" "$root" || true
  if [[ -n "${LIFEOS_LABEL:-}${LIFEOS_ICON:-}" ]]; then
    [[ -n "${LIFEOS_ICON:-}" ]] && { python3 -c 'import PIL' 2>/dev/null || pip install -q --user pillow >/dev/null 2>&1 || true; }
    python3 "$TOOLS_DIR/details.py" "$root" || log "App details: could not apply the name or icon"
  fi
  resolve_gradle "$root" || return 1
  use_jdk "$JDK_VER"
  prepare_sdk "$root"
  local bt; bt="$(optimized_build_type "$root")"
  BUILD_TYPE=release
  if [[ -n "$bt" ]]; then
    log "Build type: $bt (optimized build type defined by the project)"
    export LIFEOS_BUILD_TYPE="$bt"
    local rc=0; gradle_attempts "$root" "assemble${bt^}" || rc=$?
    if (( rc == 0 )) && BUILT="$(pick_apk "$root" "$bt")" && [[ -n "$BUILT" ]]; then BUILD_TYPE="$bt"
    else
      log "FALLBACK: the '$bt' build did not produce an APK, so building the normal release instead"
      meta build_type_fallback "$bt"; BUILT=""
    fi
  fi
  if [[ "$BUILD_TYPE" == release ]]; then
    log "Build type: release"
    gradle_attempts "$root" assembleRelease || return 1
    BUILT="$(pick_apk "$root" release)"; [[ -n "$BUILT" ]] || { echo "ERROR: Gradle finished but no release APK was found" >&2; return 1; }
  fi
  meta build_type "$BUILD_TYPE"
  meta toolchain "AGP ${AGP:-?} · Gradle $GRADLE_VER · JDK $JDK_VER"
}

# ---- Node / Flutter -------------------------------------------------------
flutter_version() {
  local v=""
  [[ -f .fvmrc ]] && v="$(sed -n 's/.*"flutter"\s*:\s*"\([^"]*\)".*/\1/p' .fvmrc | head -1)"
  [[ -z "$v" && -f .fvm/fvm_config.json ]] && v="$(sed -n 's/.*"flutterSdkVersion"\s*:\s*"\([^"]*\)".*/\1/p' .fvm/fvm_config.json | head -1)"
  [[ -z "$v" && -f pubspec.yaml ]] && v="$(sed -n "s/^\s*flutter:\s*['\"]\?\([0-9][0-9.]*\)['\"]\?\s*$/\1/p" pubspec.yaml | head -1)"
  echo "${v:-stable}"
}
