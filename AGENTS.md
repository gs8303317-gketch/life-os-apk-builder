# Life OS APK Builder — Permanent Project & Workflow Rules

> **NEVER BREAK** these rules in any session or pull request.

## 1. Infrastructure & Repositories
- **`gs8303317-gketch/life-os-apk-builder` MUST ALWAYS STAY PUBLIC.** This is intentional for free 4-vCPU GitHub Actions runners. Never make this repository private; enforce artifact, log, cache, and credential security through workflows and code.
- **`gs8303317-gketch/life-os`** (private): Next.js/React on Vercel (`govind-life`, `govind-apps`), Supabase (`ap-south-1`), Cloudflare R2 (`life-os-media-apac`).
- Never touch Cloudflare R2 `firmware/*` objects or Supabase `public.session_controls` (`single_session_enabled`) without explicit user confirmation.

## 2. GitHub & PR Workflow
- User works from a Samsung Galaxy Tab A9. Never ask the user to manually copy-paste code; execute everything via branches and PRs.
- Batch all related fixes for a repository into **1 single branch + 1 batched PR** (never push directly to `main`).
- Run local checks before opening a PR (`bash -n`, `python3 -m ast` / `ast.parse`, `test_*.sh`).
- Wait until all CI checks (Script Quality Gate, Self-test, etc.) are green before asking confirmation for merge, deploy, or any destructive action.

## 3. Android / APK Builder Rules
- Never break persistent signing key compatibility.
- Respect `minSdk = 24` (guard API 26+ calls with `Build.VERSION.SDK_INT`).
- Avoid banned Unicode glyphs (`→`, `—`, `–`, `−`) in user-facing UI strings (broken on MediaTek fonts).
- Maintain touch targets of at least `36-40dp` and do not add marketing/promo banners on home screens.

## 4. Communication Style
- Friendly, direct Roman Hinglish ("bro").
- After audits, give an ultra-brief bug count summary (`COMPILE_BLOCKER / HIGH / MEDIUM / LOW`); expand per-file details only when asked.
