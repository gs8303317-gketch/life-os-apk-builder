# Self-test

`Self-test` workflow (Actions → Self-test → Run) builds these real projects with a chosen
builder commit and prints a table (result, type, build type, versionCode, package, label,
signer SHA-256, attempts):

kotlin (Gradle, no wrapper, plus app name/package/icon) · aegis (Aegis 1.17 zip with a
`deliver` build type, its key left out) · script (repo with its own `scripts/build_apk.sh`) ·
flutter (no android folder) · flutter2 (Dart 2 project, pre null safety) · expo · capacitor (Vite) · html · webapp (Life OS web app) ·
github (android/architecture-samples at a pinned commit) · memory (the kotlin project with a 64 MB Gradle heap, to check the memory retry).

Everything is signed with `test-key.p12`, a throwaway test key (password `selftest-only`).
It is not used for any real app. Run locally: `selftest/run.sh <project> <engine dir> <out dir>`.
