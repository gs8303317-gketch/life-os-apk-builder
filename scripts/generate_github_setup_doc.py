#!/usr/bin/env python3
"""Auto-generates docs/GITHUB_SETUP.md from live .github/workflows/*.yml and builder scripts."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WF_DIR = ROOT / ".github" / "workflows"
OUT = ROOT / "docs" / "GITHUB_SETUP.md"


def parse_workflow(path: Path) -> dict:
    text = path.read_text(encoding="utf-8")
    name_m = re.search(r"^name:\s*(.+)$", text, re.MULTILINE)
    name = name_m.group(1).strip().strip("'\"") if name_m else path.stem

    triggers = []
    for key, label in [
        ("pull_request", "Pull Request"),
        ("push", "Push to main"),
        ("schedule", "Scheduled Cron"),
        ("workflow_dispatch", "Manual / Life OS API"),
    ]:
        if re.search(rf"^\s+{key}\s*:", text, re.MULTILINE) or re.search(rf"^on:\s*\[.*{key}", text, re.MULTILINE):
            triggers.append(label)

    steps = []
    for m in re.finditer(r"^\s+-\s+name:\s*(.+)$", text, re.MULTILINE):
        steps.append(m.group(1).strip().strip("'\""))

    return {
        "file": path.name,
        "name": name,
        "triggers": ", ".join(triggers) if triggers else "Custom",
        "steps": " -> ".join(steps[:6]) if steps else "See workflow YAML",
    }


def main() -> None:
    workflows = [parse_workflow(p) for p in sorted(WF_DIR.glob("*.yml"))] if WF_DIR.exists() else []
    sh_files = sorted(p.relative_to(ROOT).as_posix() for p in ROOT.rglob("*.sh") if ".git" not in p.parts)
    py_files = sorted(p.relative_to(ROOT).as_posix() for p in ROOT.rglob("*.py") if ".git" not in p.parts)

    lines = [
        "# Life OS APK Builder — GitHub Automation & Setup Guide",
        "",
        "> **Auto-synced file:** This document is automatically regenerated whenever `.github/workflows/**`, `*.sh`, or `*.py` changes on `main`.",
        "",
        "## Repository Standards",
        "",
        "- **Visibility:** Public (`gs8303317-gketch/life-os-apk-builder`, intentional for free 4-vCPU GitHub Actions runners; security enforced in workflows and scripts)",
        "- **Default Branch:** `main`",
        "- **Artifact & Log Retention:** `1 day` for job handoffs (`unsigned`/`signed`), `7 days` for self-test results; no public `launch-test` artifact uploads",
        "- **Branch Hygiene:** Automatically delete head branches **ON**",
        "- **Workflow Permissions:** Default Read-only (least privilege)",
        "",
        "## Active GitHub Actions Workflows",
        "",
        "| Workflow | File | Triggers | Pipeline Steps |",
        "| :--- | :--- | :--- | :--- |",
    ]
    for w in workflows:
        lines.append(f"| **{w['name']}** | `{w['file']}` | {w['triggers']} | {w['steps']} |")

    lines += [
        "",
        "## Builder Scripts",
        "",
        f"- **Shell scripts ({len(sh_files)}):** " + (", ".join(f"`{f}`" for f in sh_files) if sh_files else "None"),
        f"- **Python scripts ({len(py_files)}):** " + (", ".join(f"`{f}`" for f in py_files) if py_files else "None"),
        "",
        "## How Auto-Sync Works",
        "",
        "- Whenever workflows or scripts change on `main`, `.github/workflows/sync-setup-docs.yml` runs `scripts/generate_github_setup_doc.py`.",
        "- If `docs/GITHUB_SETUP.md` changed, it commits the updated guide automatically with `[skip ci]` so no extra CI loop is triggered.",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")


if __name__ == "__main__":
    main()
