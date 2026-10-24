#!/usr/bin/env bash
# Checks which Gradle build type the builder picks. Run: bash test_build_type.sh
set -uo pipefail
cd "$(dirname "$0")"
log() { :; }; meta() { :; }
source ./toolchain.sh
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
fails=0
check() { local want="$1" got; got="$(cd "$T/p" && TYPE="${2:-gradle}" optimized_build_type "$T/p")"; [[ "$got" == "$want" ]] && echo "ok   ${3}" || { echo "FAIL ${3}: got '$got', want '$want'"; fails=$((fails + 1)); }; }
fresh() { rm -rf "$T/p"; mkdir -p "$T/p/app"; echo "$1" > "$T/p/app/build.gradle.kts"; }
fresh 'android { buildTypes { release { isMinifyEnabled = false } } }';                                check ""        gradle "plain release project"
fresh 'android { buildTypes { release { } ; create("deliver") { isMinifyEnabled = true } } }';        check deliver   gradle "Kotlin DSL deliver type"
fresh $'android {\n buildTypes {\n  release { }\n  deliver {\n   minifyEnabled true\n  }\n }\n}';   check deliver   gradle "Groovy-style deliver block"
fresh 'android { buildTypes { create("deliver") { } } }';                                             check ""        flutter "other project types never switch"
fresh 'android { buildTypes { create("fast") { } } }'; echo fast > "$T/p/lifeos.buildType";         check fast      gradle "lifeos.buildType file"
fresh 'android { buildTypes { create("deliver") { } } }'; echo release > "$T/p/lifeos.buildType";   check ""        gradle "hint release keeps release"
fresh 'android { }'; echo "lifeos.buildType=ghost" > "$T/p/gradle.properties";                       check ""        gradle "hint for an undeclared type is ignored"
fresh 'android { buildTypes { create("opt") { } } }'; echo "lifeos.buildType=opt" > "$T/p/gradle.properties"; check opt gradle "gradle.properties hint"
fresh 'android { buildTypes { debug { } } }'; echo debug > "$T/p/lifeos.buildType";                 check ""        gradle "debug is never used"
fresh 'val deliverables = 1'; mkdir -p "$T/p/app/build"; echo 'create("deliver") {}' > "$T/p/app/build/x.gradle.kts"; check "" gradle "names in build output are ignored"
(( fails == 0 )) && echo "all passed" || { echo "$fails failed"; exit 1; }
