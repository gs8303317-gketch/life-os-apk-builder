#!/usr/bin/env python3
"""Cheap pre-flight checks for an Android Gradle project. Prints '==> PREFLIGHT ...' lines; never fails the build."""
import os, re, sys

root = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
issues, notes = [], []
rel = lambda p: os.path.relpath(p, root)
SKIP = {"build", ".gradle", "node_modules", ".git", ".idea"}

def walk(exts):
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if x not in SKIP]
        for f in files:
            if f.endswith(exts):
                yield os.path.join(d, f)

def read(p):
    try:
        with open(p, encoding="utf-8", errors="replace") as fh:
            return fh.read()
    except OSError:
        return ""

STRIP = re.compile(r'"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\'|//[^\n]*|/\*[\s\S]*?\*/')

def balance(path):
    src = read(path)
    code = STRIP.sub(lambda m: re.sub(r"[^\n]", " ", m.group(0)), src)
    for o, c, name in (("{", "}", "braces"), ("(", ")", "parentheses")):
        diff = code.count(o) - code.count(c)
        if diff:
            lines = src.rstrip().splitlines()
            what = f"{diff} unclosed {name}" if diff > 0 else f"{-diff} extra closing {name}"
            hint = " The file looks cut off (truncated) at the end." if diff > 0 else ""
            issues.append(f"{rel(path)}:{len(lines)} {what}.{hint} Last line: {lines[-1].strip()[:80] if lines else ''}")
            return

settings = [f for f in ("settings.gradle", "settings.gradle.kts") if os.path.exists(os.path.join(root, f))]
if not settings:
    issues.append("settings.gradle(.kts) is missing at the project root.")
gradle_files = list(walk((".gradle", ".gradle.kts")))
APP_RE = re.compile(r"^(?!.*apply\s*(\(\s*)?false).*(com\.android\.application|alias\(libs\.plugins\.android\.application\))", re.M)
app_modules = [os.path.dirname(f) for f in gradle_files if APP_RE.search(read(f)) and os.path.isdir(os.path.join(os.path.dirname(f), "src"))]
if not app_modules:
    issues.append("No app module found (no build.gradle applies the com.android.application plugin).")
for m in app_modules:
    manifest = os.path.join(m, "src", "main", "AndroidManifest.xml")
    if not os.path.exists(manifest):
        issues.append(f"{rel(manifest)} is missing.")
    build_text = "".join(read(os.path.join(m, f)) for f in ("build.gradle", "build.gradle.kts"))
    if re.search(r"com\.google\.gms\.google-services|google\.services|googleServices", build_text) and not any(
        os.path.exists(os.path.join(m, p, "google-services.json")) for p in ("", "src/main", "src/release")):
        (notes if re.search(r"MissingGoogleServicesStrategy\.(WARN|IGNORE)|servicesJSON|file\(['\"]google-services\.json", build_text) else issues).append(f"{rel(m) or '.'}: the Google Services (Firebase) plugin is applied but google-services.json is missing. Add it from the Firebase console.")
if os.path.exists(os.path.join(root, "gradlew")) and not os.path.exists(os.path.join(root, "gradle", "wrapper", "gradle-wrapper.jar")):
    notes.append("gradlew exists but gradle/wrapper/gradle-wrapper.jar is missing; the builder will provide Gradle itself.")

sources = list(walk((".kt", ".java")))
for p in sources:
    balance(p)

# Resources referenced from code/XML that do not exist (app modules only; warnings).
res_names = {}
for m in app_modules:
    for d, _, files in os.walk(os.path.join(m, "src")):
        base = os.path.basename(d)
        kind = base.split("-")[0]
        if os.sep + "res" + os.sep in d + os.sep and kind in ("layout", "drawable", "mipmap", "menu", "xml", "raw", "font", "anim", "navigation"):
            for f in files:
                res_names.setdefault(kind, set()).add(f.split(".")[0])
        if kind == "values":
            for f in files:
                for t, n in re.findall(r'<(string|color|dimen|style|integer|bool|array|string-array|plurals)\s+name="([^"]+)"', read(os.path.join(d, f))):
                    k = {"string-array": "array", "plurals": "plurals"}.get(t, t)
                    res_names.setdefault(k, set()).add(n.replace(".", "_"))
LIB_RES = re.compile(r"^(abc_|mtrl_|material_|design_|m3_|notification_|ic_launcher|exo_|common_google|googleg_|com_facebook|rn_|catalyst_|redbox_|splashscreen)")
if app_modules and os.environ.get("TYPE", "gradle") == "gradle":
    missing = set()
    for p in sources:
        for k, n in re.findall(r"(?<![\w.])R\.(layout|drawable|mipmap|string|color|menu|raw)\.(\w+)", read(p)):
            if n not in res_names.get(k, set()) and not LIB_RES.match(n):
                missing.add((rel(p), k, n))
    for p in walk((".xml",)):
        if not any(p.startswith(m) for m in app_modules):
            continue
        for k, n in re.findall(r"@(layout|drawable|mipmap|string|color|menu)/(\w+)", read(p)):
            if n not in res_names.get(k, set()) and not LIB_RES.match(n):
                missing.add((rel(p), k, n))
    for f, k, n in sorted(missing)[:20]:
        issues.append(f"{f}: refers to {k} resource '{n}', which was not found in res/.")

print("==> PREFLIGHT checks")
for n in notes:
    print(f"==> PREFLIGHT NOTE: {n}")
for i in issues:
    print(f"==> PREFLIGHT ISSUE: {i}")
if not issues:
    print("==> PREFLIGHT: no problems found")
