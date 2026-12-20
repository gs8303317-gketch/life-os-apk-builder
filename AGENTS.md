# Life OS APK Builder — Permanent Project & Workflow Rules

> **NEVER BREAK** these rules in any session or pull request.

## 1. Communication, Audit & Device Rules
- Friendly, direct Roman Hinglish ("bro"). Keep replies concise.
- Code/security audits: report ONLY exact `COMPILE_BLOCKER / HIGH / MEDIUM / LOW` counts by default; expand per-file details only when asked.
- User works from a **Samsung Galaxy Tab A9** — never give manual copy-paste steps; handle everything via branches and PRs.

## 2. Git, PR & Backup Account Workflow
- Every code change uses a **clean feature branch + 1 single batched PR** (never push directly to `main` unless explicitly asked).
- Mandatory pre-PR gate: `bash -n`, `shellcheck --shell=bash --severity=error`, `python3 -m py_compile` / `ast.parse`, `test_*.sh`, and workflow YAML checks.
- Wait until all CI checks (`Script Quality Gate`, `Self-test`, etc.) are green before asking confirmation for merge, deploy, or destructive actions.
- Only after explicit user confirmation: **squash-merge** the PR, delete the feature branch, and sync local `main`.
- **Backup Account Mode:** If Vercel/Supabase/Cloudflare plugins are not connected in this Antigravity account, skip live infra/DB actions — keep only tested code + idempotent SQL migrations (`IF NOT EXISTS`, no destructive `DROP`/`TRUNCATE`) in the PR and state that deploy/migration will run from the Main account.

## 3. Platform & End-to-End Architecture Map
- **Vercel (`govind-life.vercel.app`, apps: `govind-apps`)**: Next.js web app + API routes (`main` auto-deploys).
- **Supabase (`ap-south-1`, `bgyyxzdartwdijqphmfw`)**: Auth, Postgres DB, RLS policies (`public.session_controls` / `single_session_enabled` **UNTOUCHABLE** without explicit confirmation).
- **Cloudflare R2 (`life-os-media-apac`)**: File/APK/media storage (`firmware/*` objects **UNTOUCHABLE** without explicit confirmation).
- **GitHub Actions (`gs8303317-gketch/life-os-apk-builder`, PUBLIC)**: Triggered from Obsidian Apps Studio on free 4-vCPU runner (`build` -> `sign` -> `launch-test`) and syncs status/artifacts back to `life-os`.

## 4. Cross-Repo Contract (Zero Breakage Rule)
- **Workflow:** `.github/workflows/build.yml` (`workflow_dispatch`, dispatched by `life-os`).
- **Inputs:** `build_id` (UUID, required), `runner_token` (per-build token, masked + scrubbed from `GITHUB_EVENT_PATH`), `fast_r8` (`"true"` | `"false"`, default `"true"`).
- **Isolation & Callback:** `build` runs untrusted project code (read-only trusted cache restore, scrubbed `build.log`, `unsigned` artifact `retention-days: 1`); `sign` holds `APK_BUILDER_SECRET`; `launch-test` uses `runner_token` (no public artifact leaks). Runner POSTs updates to `${LIFEOS_URL}/api/apk-builds/runner`; `life-os` polls workflow runs + UI `4s` live polling.
- **Strict Rule:** Never change workflow filename, inputs, outputs, callback payload, or polling contract without updating **both** repos in sync.

## 5. Hard Safety, Secrets & Android Rules
- **`life-os-apk-builder` stays PUBLIC** (free 4-vCPU runner); **`life-os` stays PRIVATE**. Never commit `.env`, `.jks` keystores, tokens, or private data.
- Never weaken or revert security, SSRF, cache, or token hardening from **PR #10** (`life-os-apk-builder`) and **PR #32** (`life-os`).
- **GitHub Actions secret names (names only, zero values):** `LIFEOS_URL`, `APK_BUILDER_SECRET`.
- **Android / UI Rules:** Preserve persistent signing key compatibility; `minSdk = 24` (guard API 26+ with `Build.VERSION.SDK_INT`); avoid banned Unicode glyphs (`→`, `—`, `–`, `−`); touch targets `>=36-40dp`; zero marketing/promo banners.

## 6. Repo Tech Stack & Commands
- **Stack:** Bash scripts, Python 3 helpers, GitHub Actions Android build/signing pipeline.
- **Structure:** `build.sh`, `toolchain.sh`, `selfheal.sh`, `runner.sh`, `runner-lib.sh` (pipeline); `sign.sh`, `sign-job.sh`, `smoke.sh` (signing/smoke); `preflight.py`, `details.py`, `set_version_code.py`, `webapp.py` (helpers); `test_build_type.sh`, `test_unpack.sh`; `selftest/`; `scripts/generate_github_setup_doc.py`; `docs/`; `.github/workflows/` (`build.yml`, `script-quality-gate.yml`, `selftest.yml`, `sync-setup-docs.yml`).
- **Commands:**
  - `bash -n *.sh selftest/*.sh`
  - `shellcheck --shell=bash --severity=error *.sh selftest/*.sh`
  - `python3 -m py_compile *.py selftest/*.py scripts/*.py`
  - `bash test_build_type.sh && bash test_unpack.sh` | `bash selftest/run.sh`
