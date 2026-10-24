#!/usr/bin/env bash
set -euo pipefail
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
MANIFEST="$PROJECT_DIR/app/src/main/AndroidManifest.xml"
JAVA_DIR="$PROJECT_DIR/app/src/main/java"

rg -q 'package="com\.govind\.smartcalc"' "$MANIFEST"
if rg -n '<uses-permission' "$MANIFEST"; then
  echo "FAIL: app must remain permission-free." >&2
  exit 1
fi
EXPORTED_COUNT="$(rg -c 'android:exported="true"' "$MANIFEST" || true)"
[[ "$EXPORTED_COUNT" == "1" ]] || { echo "FAIL: expected exactly one exported component." >&2; exit 1; }
rg -q '<activity[[:space:][:print:]]*android:name="\.MainActivity"' "$MANIFEST" || rg -q 'android:name="\.MainActivity"' "$MANIFEST"
if rg -n 'java\.net\.|android\.webkit\.WebView|HttpURLConnection|URLConnection|Socket\b|ServerSocket\b' "$JAVA_DIR"; then
  echo "FAIL: network-capable API found in offline calculator." >&2
  exit 1
fi
if rg -n 'MODE_WORLD_(READABLE|WRITEABLE)|setAllowFileAccessFromFileURLs|setAllowUniversalAccessFromFileURLs' "$JAVA_DIR"; then
  echo "FAIL: unsafe platform API found." >&2
  exit 1
fi
printf 'PASS: offline permission-free security audit\n'
