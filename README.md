# Life OS APK builder

Private build runner for the Life OS "Build APK" feature. Life OS dispatches `build.yml` with a build id; `runner.sh` fetches the job from Life OS (shared secret), builds with `build.sh`, signs, uploads the APK to R2 and reports back.

Setup: copy `workflow-template/build.yml` to `.github/workflows/build.yml` (needs a token with the `workflow` scope, or add it in the GitHub web UI). Secrets: `LIFEOS_URL`, `APK_BUILDER_SECRET`.

Build type: plain Gradle projects build `release` as before. A project can ask for its own optimized build type instead: a build type named `deliver`, or an explicit `lifeos.buildType` file / `lifeos.buildType=<name>` in `gradle.properties` naming a build type it declares. Shrinking (R8) settings always come from the project; the builder never turns minify on. If that build type fails, the builder logs `FALLBACK` and builds `release`. The type used is reported as `build_type` with the signer's certificate SHA-256. Tests: `bash test_build_type.sh`.
