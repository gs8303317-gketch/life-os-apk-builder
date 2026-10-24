#!/usr/bin/env python3
"""Merges self-test result.json files into one Markdown table. Usage: report.py <dir with result-*/result.json>"""
import glob, json, os, sys

rows = []
for p in sorted(glob.glob(os.path.join(sys.argv[1], "**", "result.json"), recursive=True)):
    rows.append(json.load(open(p)))
order = ["kotlin", "aegis", "script", "flutter", "flutter2", "expo", "capacitor", "html", "webapp", "github", "memory"]
rows.sort(key=lambda r: order.index(r["fixture"]) if r["fixture"] in order else 99)
print("| Project | Result | Type | Build type | versionCode | Package | Label | Signer SHA-256 | Attempts | Size | Time |")
print("|---|---|---|---|---|---|---|---|---|---|---|")
for r in rows:
    att = int(r.get("attempts") or 1) + int(r.get("extra_attempts") or 0)
    print(f"| {r['fixture']} | {'OK' if r['ok'] else 'FAILED'} | {r['project_type']} | {r['build_type'] or '-'} | {r['version_code'] or '-'} | {r['package'] or '-'} | {r['label'] or '-'} | {(r['cert'] or '-')[:12]} | {att} | {round(r['apk_bytes']/1048576, 1)} MB | {r['seconds']//60}m{r['seconds']%60:02d}s |")
    if not r["ok"] and r.get("notes"):
        print(f"|  | {r['notes'].splitlines()[-1][:150]} |||||||||| ")
