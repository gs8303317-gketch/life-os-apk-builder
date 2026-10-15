# Life OS APK builder

Private build runner for the Life OS "Build APK" feature. Life OS dispatches `build.yml` with a build id; `runner.sh` fetches the job from Life OS (shared secret), builds with `build.sh`, signs, uploads the APK to R2 and reports back.

Setup: copy `workflow-template/build.yml` to `.github/workflows/build.yml` (needs a token with the `workflow` scope, or add it in the GitHub web UI). Secrets: `LIFEOS_URL`, `APK_BUILDER_SECRET`.
