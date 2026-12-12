# Life OS APK Builder — GitHub Automation & Setup Guide

> **Auto-synced file:** This document is automatically regenerated whenever `.github/workflows/**`, `*.sh`, or `*.py` changes on `main`.

## Repository Standards

- **Visibility:** Private (`gs8303317-gketch/life-os-apk-builder`)
- **Default Branch:** `main`
- **Artifact & Log Retention:** `7 days` (protects GitHub Free 500 MB storage quota)
- **Branch Hygiene:** Automatically delete head branches **ON**
- **Workflow Permissions:** Default Read-only (least privilege)

## Active GitHub Actions Workflows

| Workflow | File | Triggers | Pipeline Steps |
| :--- | :--- | :--- | :--- |
| **Build APK** | `build.yml` | Manual / Life OS API | Check inputs -> Free disk space (if low) -> Restore Gradle caches -> Build (unsigned) -> Hand over to signing -> Prune Gradle cache |
| **Script Quality Gate** | `script-quality-gate.yml` | Pull Request, Manual / Life OS API | Checkout code -> Check Bash syntax & ShellCheck errors -> Check Python syntax |
| **Self-test** | `selftest.yml` | Push to main, Manual / Life OS API | Unit tests -> Free disk space -> Cache group -> Restore dependency caches -> Build ${{ matrix.fixture }} -> Save dependency caches |
| **Sync Setup Docs** | `sync-setup-docs.yml` | Push to main, Manual / Life OS API | Checkout main -> Generate docs/GITHUB_SETUP.md -> Commit updated guide if changed |

## Builder Scripts

- **Shell scripts (16):** `build.sh`, `runner-lib.sh`, `runner.sh`, `selfheal.sh`, `selftest/fixtures/script/scripts/build_apk.sh`, `selftest/fixtures/script/scripts/run_tests.sh`, `selftest/fixtures/script/scripts/security_audit.sh`, `selftest/fixtures/script/scripts/verify_apk.sh`, `selftest/fixtures/script/scripts/verify_repo_safe.sh`, `selftest/run.sh`, `sign-job.sh`, `sign.sh`, `smoke.sh`, `test_build_type.sh`, `test_unpack.sh`, `toolchain.sh`
- **Python scripts (6):** `details.py`, `preflight.py`, `scripts/generate_github_setup_doc.py`, `selftest/report.py`, `set_version_code.py`, `webapp.py`

## How Auto-Sync Works

- Whenever workflows or scripts change on `main`, `.github/workflows/sync-setup-docs.yml` runs `scripts/generate_github_setup_doc.py`.
- If `docs/GITHUB_SETUP.md` changed, it commits the updated guide automatically with `[skip ci]` so no extra CI loop is triggered.
