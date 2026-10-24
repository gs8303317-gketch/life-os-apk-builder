# Sourced by build.sh. Toolchain resolution (Gradle/JDK/SDK/Node/Flutter), pre-flight and one smart retry.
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

# Minimum Gradle for an AGP version (from the AGP compatibility table) and the max that is known safe.
gradle_min_for_agp() {
  case "$1" in
    4.*|3.*) echo 6.7.1;; 7.0*) echo 7.0.2;; 7.1*) echo 7.2;; 7.2*) echo 7.3.3;; 7.3*) echo 7.4.2;; 7.4*) echo 7.5;;
    8.0*) echo 8.0;; 8.1*) echo 8.0;; 8.2*) echo 8.2;; 8.3*) echo 8.4;; 8.4*) echo 8.6;; 8.5*) echo 8.7;; 8.6*) echo 8.7;;
    8.7*) echo 8.9;; 8.8*) echo 8.10.2;; 8.9*) echo 8.11.1;; 8.10*) echo 8.11.1;; 8.11*) echo 8.13;; 8.12*) echo 8.13;; 8.13*) echo 8.13;;
    9.0*) echo 9.1.0;; 9.1*) echo 9.1.0;; 9.*) echo 9.3.1;; *) echo 8.10.2;;
  esac
}
gradle_pick_for_agp() {   # a well-tested patch release in the compatible line
  case "$1" in
    4.*|3.*) echo 6.9.4;; 7.0*|7.1*|7.2*|7.3*|7.4*) echo 7.6.4;;
    8.0*|8.1*) echo 8.0.2;; 8.2*) echo 8.2.1;; 8.3*) echo 8.4;; 8.4*) echo 8.6;; 8.5*|8.6*) echo 8.7;;
    8.7*) echo 8.9;; 8.8*) echo 8.10.2;; 8.9*|8.10*) echo 8.11.1;; 8.1[1-3]*) echo 8.14.3;;
    9.0*|9.1*) echo 9.1.0;; 9.*) echo 9.3.1;; *) echo 8.10.2;;
  esac
}
gradle_max_for_agp() {    # Gradle 9 drops APIs that older AGP needs
  case "$1" in 9.*) echo 99;; 8.1[1-3]*) echo 9.9;; 7.*|4.*|3.*) echo 7.99;; *) echo 8.99;; esac
}
jdk_for() {   # $1 AGP, $2 Gradle
  local agp="$1" g="$2"
  if [[ -n "$agp" ]] && ! ver_ge "$agp" 7.0; then echo 11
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
gradle_dist() {   # download (cached) and print the gradle binary for version $1
  local v="$1" base="${GRADLE_USER_HOME:-$HOME/.gradle}/lifeos-dists"; mkdir -p "$base"
  if [[ ! -x "$base/gradle-$v/bin/gradle" ]]; then
    curl -fsSL --retry 3 -o "$base/gradle-$v.zip" "https://services.gradle.org/distributions/gradle-$v-bin.zip" >&2 || return 1
    unzip -qo "$base/gradle-$v.zip" -d "$base" >&2 && rm -f "$base/gradle-$v.zip"
  fi
  echo "$base/gradle-$v/bin/gradle"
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
  local kt; kt="$(kotlin_version "$root")"
  local wv; wv="$(wrapper_version "$root")"
  local min max; min="$(gradle_min_for_agp "$AGP")"; max="$(gradle_max_for_agp "$AGP")"
  local why
  if [[ -z "$AGP" && -n "$wv" ]]; then GRADLE_VER="$wv"; why="from the project's Gradle wrapper (AGP version is managed by the framework)"
  elif [[ -n "$wv" ]] && ver_ge "$wv" "$min" && ver_ge "$max" "$wv"; then GRADLE_VER="$wv"; why="from the project's Gradle wrapper"
  elif [[ -n "$wv" ]]; then GRADLE_VER="$(gradle_pick_for_agp "$AGP")"; why="the wrapper asks for $wv, which does not work with AGP $AGP"
  else GRADLE_VER="$(gradle_pick_for_agp "$AGP")"; why="no Gradle wrapper; matched to AGP ${AGP:-default}"; fi
  JDK_VER="$(jdk_for "$AGP" "$GRADLE_VER")"
  if [[ -n "$kt" && -n "$AGP" ]] && ver_ge "$AGP" 8.0 && ! ver_ge "$kt" 1.8; then log "Warning: Kotlin $kt is very old for AGP $AGP; the build may fail. Kotlin 1.9 or newer is recommended."; fi
  log "Toolchain: AGP ${AGP:-unknown}, Kotlin ${kt:-none}, Gradle $GRADLE_VER ($why), JDK $JDK_VER"
  meta toolchain "AGP ${AGP:-?} · Gradle $GRADLE_VER · JDK $JDK_VER"
  if [[ -f "$root/gradlew" && -f "$root/gradle/wrapper/gradle-wrapper.jar" && "$GRADLE_VER" == "$wv" ]]; then
    chmod +x "$root/gradlew"; GRADLE_BIN="$root/gradlew"
  else
    GRADLE_BIN="$(gradle_dist "$GRADLE_VER")" || { echo "ERROR: Could not download Gradle $GRADLE_VER" >&2; return 1; }
    if [[ -f "$root/gradlew" ]]; then log "Not using the project's gradlew (wrapper jar missing or version replaced); using Gradle $GRADLE_VER"; fi
  fi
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
  (cd "$root" && "$GRADLE_BIN" --no-daemon --stacktrace "$@") 2>&1 | tee "$WORK/gradle.log"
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

# Self-heal: pick the next fix for a toolchain/setup failure. Each fix is used at most once.
retry_fix() {
  local root="$1" l="$WORK/gradle.log" v
  v="$(grep -oE 'Minimum supported Gradle version is [0-9]+(\.[0-9]+)*' "$l" | grep -oE '[0-9]+(\.[0-9]+)*$' | head -1 || true)"
  if [[ -n "$v" ]] && ! applied "gradle-$v"; then mark "gradle-$v"; log "Fix: the project needs Gradle $v"; GRADLE_VER="$v"; GRADLE_BIN="$(gradle_dist "$v")"; return 0; fi
  if grep -qE 'Unsupported class file major version|requires Java [0-9]+|Android Gradle plugin requires Java|incompatible with Java|Could not determine java version|invalid source release|release version [0-9]+ not supported' "$l"; then
    v="$(grep -oE 'requires Java [0-9]+' "$l" | grep -oE '[0-9]+' | head -1 || true)"
    for c in $v 21 17 11; do if [[ "$c" != "$JDK_VER" ]] && ! applied "jdk-$c" && [[ -n "$(jdk_home "$c")" ]]; then mark "jdk-$c"; log "Fix: switching to JDK $c"; JDK_VER="$c"; use_jdk "$c"; return 0; fi; done
  fi
  if grep -qE "Failed to find (target with hash string|Platform SDK|Build Tools)|failed to find target|SDK location not found|not accepted the license|licen[cs]es? .*not.*accepted|NDK .*not (installed|configured)|CMake .*not found" "$l" && ! applied sdk; then
    mark sdk; log "Fix: installing missing Android SDK packages and accepting licences"; accept_licenses
    for v in $(grep -oE "android-[0-9]{2}" "$l" | sort -u); do ensure_sdk_package "platforms;$v"; done
    for v in $(grep -oE "Build Tools revision [0-9]+(\.[0-9]+)*" "$l" | grep -oE '[0-9]+(\.[0-9]+)*$' | sort -u); do ensure_sdk_package "build-tools;$v"; done
    for v in $(grep -oE "NDK .*[0-9]+\.[0-9]+\.[0-9]+" "$l" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | sort -u); do ensure_sdk_package "ndk;$v"; done
    echo "sdk.dir=$SDK" > "$root/local.properties"; return 0; fi
  if grep -qE 'Java heap space|GC overhead limit|Metaspace|OutOfMemoryError|Daemon .*disappeared|Expiring Daemon|Gradle build daemon disappeared|garbage collector is thrashing|daemon has been stopped|Killed' "$l" && ! applied memory; then
    mark memory; log "Fix: giving Gradle more memory"; printf '\norg.gradle.jvmargs=-Xmx5g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8\nkotlin.daemon.jvmargs=-Xmx2g\norg.gradle.workers.max=2\n' >> "$root/gradle.properties"; return 0; fi
  if grep -qE 'SigningConfig|signing config|Keystore file .* not found|keystore.*(not found|was tampered)|validateSigning' "$l" && ! applied nosign; then
    mark nosign; log "Fix: removing the project's own signing setup (Life OS signs the APK)"
    sed -i -E '/^\s*signingConfig\s*(=)?\s*signingConfigs\./d' $(find "$root" -name 'build.gradle*' -not -path '*/build/*') 2>/dev/null || true; return 0; fi
  if grep -qE 'Could not (resolve|GET|HEAD|download)|Read timed out|Connection reset|Received status code (5[0-9]{2}|429)|Could not find [a-zA-Z0-9_.-]+:[a-zA-Z0-9_.-]+' "$l" && ! applied mirrors; then
    mark mirrors; log "Fix: adding fallback Maven repositories and refreshing dependencies"
    cat > "$INIT_DIR/lifeos-mirrors.gradle" <<'GR'
def extra = { r -> r.google(); r.mavenCentral(); r.maven { url "https://maven-central.storage-download.googleapis.com/maven2/" }; r.maven { url "https://jitpack.io" }; r.gradlePluginPortal() }
settingsEvaluated { s -> s.pluginManagement.repositories(extra); try { s.dependencyResolutionManagement.repositories(extra) } catch (ignored) {} }
allprojects { buildscript.repositories(extra); try { repositories(extra) } catch (ignored) {} }
GR
    EXTRA_ARGS="--refresh-dependencies"; return 0; fi
  if grep -qE 'Unsupported Gradle|is incompatible with Gradle|was compiled with an incompatible version|No signature of method|Could not find method .* for arguments|Could not get unknown property|has been removed|is not supported by this version|API .* is obsolete|Unable to load class' "$l"; then
    for v in "$(gradle_pick_for_agp "$AGP")" "$(gradle_min_for_agp "$AGP")" 8.10.2 8.14.3; do
      if [[ "$v" != "$GRADLE_VER" ]] && ! applied "gradle-$v"; then mark "gradle-$v"; log "Fix: trying Gradle $v (matches AGP ${AGP:-default})"; GRADLE_VER="$v"; GRADLE_BIN="$(gradle_dist "$v")"; return 0; fi
    done
  fi
  if grep -qE "Kotlin.*(incompatible|Incompatible)|Module was compiled with an incompatible version of Kotlin|kotlin.*metadata.*version" "$l" && ! applied kotlin; then
    mark kotlin; log "Fix: suppressing Kotlin/Compose version-compatibility checks"
    printf '\nkotlin.suppressKotlinVersionCompatibilityCheck=true\nandroid.suppressUnsupportedCompileSdk=36\n' >> "$root/gradle.properties"; return 0; fi
  # Unknown setup failure: one clean attempt with refreshed dependencies and without the configuration cache.
  # Builder-generated native project (expo prebuild / Capacitor wrap) missing template colours, e.g. splashscreen_background.
  if [[ -n "${GENERATED_ANDROID:-}" ]] && grep -qE "resource color/[A-Za-z0-9_]+ .*not found" "$l" && ! applied colors; then
    mark colors; local vals="$root/app/src/main/res/values/colors.xml" c
    [[ -f "$vals" ]] || printf '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n' > "$vals"
    for c in $(grep -oE "resource color/[A-Za-z0-9_]+ " "$l" | awk -F/ '{print $2}' | sort -u); do
      grep -q "name=\"$c\"" "$vals" || sed -i "s#</resources>#  <color name=\"$c\">\#FFFFFF</color>\n</resources>#" "$vals"; done
    log "Fix: the generated native project is missing template colours; adding defaults to generated colors.xml (temporary copy)"; return 0; fi
  # Unknown setup failure: generic fallbacks, one at a time.
  if ! applied clean; then mark clean; log "Fix: clean retry with refreshed dependencies"; EXTRA_ARGS="--refresh-dependencies --no-configuration-cache --no-build-cache"; return 0; fi
  if ! applied memory; then mark memory; log "Fix: giving Gradle more memory"; printf '\norg.gradle.jvmargs=-Xmx5g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8\n' >> "$root/gradle.properties"; return 0; fi
  for c in 21 17; do if [[ "$c" != "$JDK_VER" ]] && ! applied "jdk-$c" && [[ -n "$(jdk_home "$c")" ]]; then mark "jdk-$c"; log "Fix: trying JDK $c"; JDK_VER="$c"; use_jdk "$c"; return 0; fi; done
  return 1
}

EXTRA_ARGS=""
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

# Gradle build with the self-heal retry loop. $1 root, $2 Gradle task.
gradle_attempts() {
  local root="$1" task="$2" attempt=1 max=4
  while true; do
    log "ATTEMPT $attempt/$max: $task, Gradle $GRADLE_VER, JDK $JDK_VER${EXTRA_ARGS:+, $EXTRA_ARGS}"
    # shellcheck disable=SC2086
    if run_gradle "$root" "$task" $EXTRA_ARGS; then break; fi
    meta attempts "$attempt"
    if is_code_error; then
      # Small, unambiguous slips (extra }, smart quotes, copy leftovers…) are fixed in this temporary copy only, then built once more.
      if [[ -z "${AUTOFIX_TRIED:-}" ]]; then
        AUTOFIX_TRIED=1; AUTOFIX_BACKUP="$WORK/autofix-originals"
        log "Compile errors found. Checking for small mistakes that are safe to fix in the build copy only"
        if python3 "$TOOLS_DIR/autofix.py" "$root" "$AUTOFIX_BACKUP"; then
          log "Building again with the auto-fixes"; AUTOFIX_ACTIVE=1; attempt=$((attempt + 1)); continue
        fi
        log "No safe automatic fix found"
      elif [[ -n "${AUTOFIX_ACTIVE:-}" ]]; then
        python3 "$TOOLS_DIR/autofix.py" --revert "$root" "$AUTOFIX_BACKUP"; AUTOFIX_ACTIVE=""
        log "AUTO-FIX REVERTED: the auto-fixes did not make the code compile, so the original files were put back. The errors need a real fix."
      fi
      log "STOP: the failure is in the app's own code (compiler errors). The builder does not change app code beyond safe small fixes, so it will not retry."; meta failure_kind code; return 2
    fi
    if (( attempt >= max + ${AUTOFIX_TRIED:-0} )); then log "STOP: still failing after $attempt attempts with different toolchains."; return 1; fi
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
use_project_node() {
  local want=""
  [[ -f .nvmrc ]] && want="$(tr -d ' v\r\n' < .nvmrc)"
  [[ -z "$want" && -f .node-version ]] && want="$(tr -d ' v\r\n' < .node-version)"
  [[ -z "$want" && -f package.json ]] && want="$(node -e 'const e=(require("./package.json").engines||{}).node||"";const m=e.match(/\d+/g);process.stdout.write(m?String(Math.max(...m.filter(x=>+x>=14&&+x<=24).map(Number),0)||""):"")' 2>/dev/null)"
  want="${want%%.*}"; [[ "$want" =~ ^[0-9]+$ ]] || { log "Node $(node -v) (no version requested by the project)"; return; }
  [[ "$(node -v | tr -d v | cut -d. -f1)" == "$want" ]] && { log "Node $(node -v) (as requested)"; return; }
  local dir="$HOME/.cache/lifeos-node/$want"
  if [[ ! -x "$dir/bin/node" ]]; then
    local tgz; tgz="$(curl -fsSL "https://nodejs.org/dist/latest-v$want.x/" | grep -oE "node-v$want\.[0-9]+\.[0-9]+-linux-x64\.tar\.xz" | head -1)"
    [[ -n "$tgz" ]] && mkdir -p "$dir" && curl -fsSL "https://nodejs.org/dist/latest-v$want.x/$tgz" | tar -xJ -C "$dir" --strip-components=1 || { log "Could not get Node $want; using $(node -v)"; return; }
  fi
  export PATH="$dir/bin:$PATH"; log "Node $(node -v) (requested by the project)"
}
flutter_version() {
  local v=""
  [[ -f .fvmrc ]] && v="$(sed -n 's/.*"flutter"\s*:\s*"\([^"]*\)".*/\1/p' .fvmrc | head -1)"
  [[ -z "$v" && -f .fvm/fvm_config.json ]] && v="$(sed -n 's/.*"flutterSdkVersion"\s*:\s*"\([^"]*\)".*/\1/p' .fvm/fvm_config.json | head -1)"
  [[ -z "$v" && -f pubspec.yaml ]] && v="$(sed -n "s/^\s*flutter:\s*['\"]\?\([0-9][0-9.]*\)['\"]\?\s*$/\1/p" pubspec.yaml | head -1)"
  echo "${v:-stable}"
}
