# Life OS APK Builder — Permanent Project & Workflow Rules

> **NEVER BREAK** these rules in any session or pull request.

## 1. Infrastructure & Hard Safety Guardrails
- **`gs8303317-gketch/life-os-apk-builder`** is intentionally a **PUBLIC** repo (free 4-vCPU GitHub Actions runner). **Never make this repository private** and **never hardcode secrets or tokens**; enforce artifact, log, cache, and credential security through workflows and code.
- **`gs8303317-gketch/life-os`** is a **PRIVATE** repo: Next.js/React on Vercel (prod: `govind-life.vercel.app`, apps: `govind-apps`), Supabase (`ap-south-1`, `bgyyxzdartwdijqphmfw`), Cloudflare R2 (`life-os-media-apac`).
- **Protected resources:** Never touch, modify, or delete Cloudflare R2 `firmware/*` objects or Supabase `public.session_controls` (`single_session_enabled`) without explicit user confirmation.

## 2. GitHub & PR Workflow
- User works from a **Samsung Galaxy Tab A9**. Never ask the user to manually copy-paste code; execute everything through branches and PRs.
- For every code change, use a **clean feature branch + 1 single batched PR** (never push directly to `main`).
- Run full local checks (`bash -n`, `shellcheck --shell=bash --severity=error`, `python3 -m py_compile` / `ast.parse`, `test_*.sh`) before opening a PR.
- Wait until all CI checks (`Script Quality Gate`, `Self-test`, etc.) are green before asking confirmation for merge, deploy, or any destructive action.
- Only after explicit user confirmation: **squash-merge** the PR, delete the feature branch, and sync local `main`.

## 3. Android / APK Builder Rules
- Never break persistent signing key compatibility.
- Respect `minSdk = 24` (guard API 26+ calls with `Build.VERSION.SDK_INT`).
- Avoid banned Unicode glyphs (`→`, `—`, `–`, `−`) in user-facing UI strings (broken on MediaTek fonts).
- Maintain touch targets of at least `36-40dp` and do not add marketing/promo banners on home screens.

## 4. Communication & Audit Style
- Friendly, direct Roman Hinglish ("bro"). Keep replies concise.
- After code/security audits, report ONLY the exact bug count summary (`COMPILE_BLOCKER / HIGH / MEDIUM / LOW`) by default; expand per-file details only when asked.

## 5. Repo Tech Stack & Commands
- **Stack:** Bash scripts, Python 3 helpers, GitHub Actions Android build/signing pipeline.
- **Structure & Key Scripts:**
  - `build.sh`, `toolchain.sh`, `selfheal.sh`, `runner.sh`, `runner-lib.sh` — APK build pipeline & self-healing
  - `sign.sh`, `sign-job.sh`, `smoke.sh` — APK signing & smoke checks
  - `preflight.py`, `details.py`, `set_version_code.py`, `webapp.py` — validation, metadata, versioning & webapp helpers
  - `test_build_type.sh`, `test_unpack.sh` — unit/shell tests
  - `selftest/` — end-to-end self-test harness (`run.sh`, `report.py`, `fixtures/`, `test-key.p12`)
  - `scripts/` — `generate_github_setup_doc.py`
  - `docs/` — `GITHUB_SETUP.md`, `selfheal-usage.md`
  - `.github/workflows/` — `build.yml`, `script-quality-gate.yml`, `selftest.yml`, `sync-setup-docs.yml`
- **Key Commands:**
  - Bash syntax: `bash -n *.sh selftest/*.sh`
  - ShellCheck (errors): `shellcheck --shell=bash --severity=error *.sh selftest/*.sh`
  - Python syntax: `python3 -m py_compile *.py selftest/*.py scripts/*.py`
  - Shell tests: `bash test_build_type.sh && bash test_unpack.sh`
  - Self-test: `bash selftest/run.sh`
