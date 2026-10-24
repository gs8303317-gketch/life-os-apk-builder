# Life OS APK builder

Private GitHub Actions builder for the Life OS "Build APK" feature. Life OS queues a build and dispatches
`.github/workflows/build.yml` on `main` with `build_id` and `runner_token` (a random token made for that
one build; Life OS keeps only its hash and stops accepting it when the build ends).

## How a build runs

| Job | Runs | Credential | Does |
|---|---|---|---|
| `build` | the project's own build code | `runner_token` only | `runner.sh`: gets the job (`start`, no keys), downloads the project, `build.sh` makes an **unsigned** APK, hands APK + log + facts to `sign` |
| `sign` | builder code only, fresh machine | `APK_BUILDER_SECRET` | `sign-job.sh`: gets the app's key (`signing`) or creates and saves a new one (`keystore`), `sign.sh` signs (zipalign + apksigner), uploads APK and log, reports (`finish`), deletes the key |
| `launch-test` | the signed APK on an emulator | `runner_token` only | `smoke.sh`: installs, opens, screenshot, crash check (`smoke`) |

The key never reaches a machine that runs project code. `build_apk.sh` projects get a throwaway key for
their own signing step; `sign.sh` replaces that signature with the app's key.

## Engine (`build.sh`)

1. Unpack `.zip`, `.tar.gz`/`.tgz`/`.tar`, `.7z`, `.rar` (no links, nothing outside the folder, disk check).
2. Detect the type: web app, Flutter, Capacitor, Cordova, React Native/Expo, Gradle, `build_apk.sh`, web build, plain HTML.
3. Gradle init scripts (build copy only): remove project signing configs, versionCode at least `LIFEOS_MIN_VERSION_CODE`, package id from Life OS.
4. Build (`toolchain.sh`, `selfheal.sh`). The project's Gradle wrapper is used when its jar matches Gradle's
   official checksums; otherwise, or without a wrapper, an official Gradle checked against its SHA-256.
   Up to 3 Gradle attempts, each only for a known builder-side cause: missing SDK/NDK packages, out of
   memory (more heap via `org.gradle.jvmargs`), missing generated colour resources, one network retry.
   App code errors stop at once.
5. Build type: `release`, or the project's own `deliver` / `lifeos.buildType`; if that fails, `FALLBACK` to `release`.

Facts go to `$OUT_META` as plain `key=value` lines (`project_type`, `build_type`, `toolchain`, `attempts`,
`version_code`, ...). The signing job reads only whitelisted keys and never runs that file.

## Caches

App builds only **restore** caches, by exact key: `lifeos-deps-v3-gradle-<commit>` and
`lifeos-deps-v3-flutter-<commit>`. They are made by the Self-test workflow on every push to `main`, from
known projects. Right after a push, builds run without caches until that Self-test finishes.

## Self-test

`.github/workflows/selftest.yml` builds fixed projects (Kotlin, Aegis, `build_apk.sh`, Flutter 3 and
Dart 2, Expo, Capacitor, HTML, web app, a GitHub repo, low memory) with any engine commit and prints a table
(result, type, build type, versionCode, package, label, test-key certificate, attempts). Run it before
merging engine changes: Actions → Self-test → engine_ref = a branch or full commit SHA. Details: `selftest/README.md`.
Unit tests: `bash test_build_type.sh`, `bash test_unpack.sh`.

## Setup

Secrets: `LIFEOS_URL`, `APK_BUILDER_SECRET`. Life OS needs `APK_BUILDER_REPO`, `GITHUB_DISPATCH_TOKEN`,
`APK_BUILDER_SECRET`, `APK_SIGNING_KEY`. Never commit a real signing key (`selftest/test-key.p12` is a test key).
