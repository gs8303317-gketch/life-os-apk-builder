#!/usr/bin/env bash
# Tests the "Unpacking source" step of build.sh with every supported archive format.
# Needs 7zz/7z for .7z and rar for making the .rar sample (skipped when missing).
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
sed -n '/^log "Unpacking source"/,/^PY$/p' "$HERE/build.sh" > "$T/unpack.sh"
fails=0
unpack() { SRC="$T/out-$RANDOM"; mkdir -p "$SRC"; ( log() { echo "==> $*"; }; SRC_ZIP="$1"; source "$T/unpack.sh" ) >"$T/log" 2>&1; }
ok() { echo "ok   $1"; }
bad() { echo "FAIL $1"; cat "$T/log"; fails=$((fails+1)); }
P="$T/p/MyApp"; mkdir -p "$P/app/src" && echo 'rootProject.name="x"' > "$P/settings.gradle" && echo 'k' > "$P/app/src/Main.kt" && printf '#!/bin/sh\n' > "$P/gradlew" && chmod 755 "$P/gradlew" && ln -s ../../outside "$P/link"
cd "$T/p"
check() { # name archive
  if unpack "$2" && [[ -f "$SRC/MyApp/settings.gradle" && -f "$SRC/MyApp/app/src/Main.kt" && -x "$SRC/MyApp/gradlew" && ! -e "$SRC/MyApp/link" ]]; then ok "$1"; else bad "$1"; fi
}
python3 - "$T/a.zip" <<'PY'
import os, stat, sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w", zipfile.ZIP_DEFLATED) as z:
    for root, dirs, files in os.walk("MyApp"):
        for n in files + [d for d in dirs if os.path.islink(os.path.join(root, d))]:
            p = os.path.join(root, n)
            if os.path.islink(p):
                i = zipfile.ZipInfo(p); i.external_attr = (stat.S_IFLNK | 0o777) << 16; z.writestr(i, os.readlink(p))
            else: z.write(p)
PY
check zip "$T/a.zip"
tar czf "$T/a.tgz" MyApp && check tar.gz "$T/a.tgz"
tar cf "$T/a.tar" MyApp && check tar "$T/a.tar"
SZ="$(command -v 7zz || command -v 7z || true)"
if [[ -n "$SZ" ]]; then
  "$SZ" a -snl -bd "$T/a.7z" MyApp >/dev/null && check 7z "$T/a.7z"
  "$SZ" a -bd -snl -psecret -mhe=on "$T/pw.7z" MyApp >/dev/null && { unpack "$T/pw.7z"; grep -q "PASSWORD ARCHIVE" "$T/log" && ok "7z with password: clear message" || bad "7z with password"; }
else echo "skip 7z (no 7z tool)"; fi
if command -v rar >/dev/null && [[ -n "$SZ" ]]; then
  rar a -r -ol -idq "$T/a.rar" MyApp && check rar "$T/a.rar"
  rar a -r -ol -idq -psecret "$T/pw.rar" MyApp && { unpack "$T/pw.rar"; grep -q "PASSWORD ARCHIVE" "$T/log" && ok "rar with password: clear message" || bad "rar with password"; }
else echo "skip rar (no rar or 7z tool)"; fi
python3 - "$T/evil.tgz" <<'PY'
import io, sys, tarfile
with tarfile.open(sys.argv[1], "w:gz") as t:
    d = b"x"; i = tarfile.TarInfo("../escape.txt"); i.size = 1; t.addfile(i, io.BytesIO(d))
PY
unpack "$T/evil.tgz"; [[ ! -e "$T/escape.txt" ]] && grep -q "Unsafe path" "$T/log" && ok "tar path escape blocked" || bad "tar path escape"
echo "not an archive" > "$T/junk.zip"; unpack "$T/junk.zip"; grep -q "UNSUPPORTED ARCHIVE" "$T/log" && ok "unknown file: clear message" || bad "unknown file"
# Android project kept in a subfolder of a repository is found.
sed -n '/^find_gradle_root() {/,/^}/p' "$HERE/build.sh" > "$T/root.sh"
R="$T/repo"; mkdir -p "$R/mobile/MyApp/app" "$R/docs" && echo 'include(":app")' > "$R/mobile/MyApp/settings.gradle.kts" && echo 'plugins { id("com.android.application") }' > "$R/mobile/MyApp/app/build.gradle.kts" && echo hi > "$R/README.md"
got="$(cd "$R" && source "$T/root.sh" && find_gradle_root)"; [[ "$got" == "./mobile/MyApp" ]] && ok "project in a subfolder" || { echo "got: $got" > "$T/log"; bad "project in a subfolder"; }
[[ $fails -eq 0 ]] && echo "All unpack tests passed" || { echo "$fails failed"; exit 1; }
