#!/usr/bin/env python3
"""Cheap pre-flight checks for an Android Gradle project. Prints '==> PREFLIGHT ...' lines; never fails the build."""
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

try:
    import tomllib
except ImportError:  # Python < 3.11 fallback
    tomllib = None

root = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
issues, notes = [], []
rel = lambda p: os.path.relpath(p, root)
SKIP = {"build", ".gradle", "node_modules", ".git", ".idea"}
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


def walk(exts):
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if x not in SKIP]
        for f in files:
            if f.endswith(exts):
                yield os.path.join(d, f)


def read(p):
    try:
        with open(p, encoding="utf-8-sig", errors="replace") as fh:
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


def check_merge_conflicts(paths):
    start_re = re.compile(r"^<{7} ", re.M)
    end_re = re.compile(r"^(?:={7}$|>{7} )", re.M)
    found = 0
    for p in paths:
        src = read(p)
        m = start_re.search(src)
        if m and end_re.search(src, m.end()):
            line_no = src.count("\n", 0, m.start()) + 1
            issues.append(f"{rel(p)}:{line_no} contains unresolved Git merge conflict markers.")
            found += 1
            if found >= 10:
                return


def parse_sdk_int(text, key):
    m = re.search(rf"\b{key}(?:Version)?\s*(?:=|\s)\s*(\d+)\b", text)
    return int(m.group(1)) if m else None


def check_xml_file(path):
    src = read(path)
    if not src.strip():
        issues.append(f"{rel(path)}: XML file is empty.")
        return None
    try:
        return ET.fromstring(src)
    except ET.ParseError as exc:
        line_col = f":{exc.position[0]}" if getattr(exc, "position", None) else ""
        issues.append(f"{rel(path)}{line_col} has invalid XML syntax ({exc}).")
        return None


def check_manifest(manifest_path, target_sdk):
    tree = check_xml_file(manifest_path)
    if tree is None:
        return
    app_el = tree.find("application")
    if app_el is None:
        issues.append(f"{rel(manifest_path)}: missing <application> tag.")
        return

    has_launcher = False
    missing_exported = []
    for tag in ("activity", "activity-alias", "service", "receiver"):
        for comp in app_el.findall(tag):
            filters = comp.findall("intent-filter")
            if not filters:
                continue
            comp_name = comp.attrib.get(f"{ANDROID_NS}name", f"<{tag}>")
            for flt in filters:
                actions = {a.attrib.get(f"{ANDROID_NS}name", "") for a in flt.findall("action")}
                cats = {c.attrib.get(f"{ANDROID_NS}name", "") for c in flt.findall("category")}
                if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in cats:
                    has_launcher = True
            if (target_sdk is None or target_sdk >= 31) and f"{ANDROID_NS}exported" not in comp.attrib:
                missing_exported.append(f"{tag} '{comp_name}'")

    if not has_launcher:
        notes.append(f"{rel(manifest_path)}: no LAUNCHER activity found (app will not show an icon in the launcher).")
    if missing_exported:
        sample = ", ".join(missing_exported[:5])
        issues.append(
            f"{rel(manifest_path)}: android:exported is required on Android 12+ (targetSdk {target_sdk or '31+'}) "
            f"for components with <intent-filter>: {sample}."
        )


def check_json_file(path):
    src = read(path)
    if not src.strip():
        issues.append(f"{rel(path)}: JSON file is empty.")
        return
    try:
        json.loads(src)
    except json.JSONDecodeError as exc:
        issues.append(f"{rel(path)}:{exc.lineno} has invalid JSON ({exc.msg}).")


def check_toml_file(path):
    if tomllib is None:
        return
    src = read(path)
    try:
        tomllib.loads(src)
    except Exception as exc:
        issues.append(f"{rel(path)}: invalid TOML syntax ({exc}).")


settings = [f for f in ("settings.gradle", "settings.gradle.kts") if os.path.exists(os.path.join(root, f))]
if not settings:
    issues.append("settings.gradle(.kts) is missing at the project root.")

gradle_files = list(walk((".gradle", ".gradle.kts")))
APP_RE = re.compile(r"^(?!.*apply\s*(\(\s*)?false).*(com\.android\.application|alias\(libs\.plugins\.android\.application\))", re.M)
app_modules = [os.path.dirname(f) for f in gradle_files if APP_RE.search(read(f)) and os.path.isdir(os.path.join(os.path.dirname(f), "src"))]
if not app_modules:
    issues.append("No app module found (no build.gradle applies the com.android.application plugin).")

# Check Gradle version catalog (gradle/libs.versions.toml) syntax if present.
libs_toml = os.path.join(root, "gradle", "libs.versions.toml")
if os.path.exists(libs_toml):
    check_toml_file(libs_toml)

# Check root package.json / app.json if present (e.g., Capacitor/Expo/RN/hybrid projects).
for json_name in ("package.json", "app.json"):
    jp = os.path.join(root, json_name)
    if os.path.exists(jp):
        check_json_file(jp)

# Detect hardcoded developer-machine paths in Gradle scripts.
LOCAL_PATH_RE = re.compile(r'["\'](?:[A-Za-z]:\\\\[^\n"\']+|/Users/[^\n"\']+|/home/(?!runner/)[^\n"\']+)["\']')
for gf in gradle_files:
    gtext = read(gf)
    m = LOCAL_PATH_RE.search(gtext)
    if m:
        line_no = gtext.count("\n", 0, m.start()) + 1
        notes.append(f"{rel(gf)}:{line_no} contains a hardcoded local path ({m.group(0)[:60]}); this may fail on the cloud builder.")

for m in app_modules:
    build_text = "".join(read(os.path.join(m, f)) for f in ("build.gradle", "build.gradle.kts"))
    compile_sdk = parse_sdk_int(build_text, "compileSdk")
    target_sdk = parse_sdk_int(build_text, "targetSdk")
    min_sdk = parse_sdk_int(build_text, "minSdk")

    if compile_sdk is None and not re.search(r"compileSdk", build_text):
        notes.append(f"{rel(m) or '.'}: compileSdk is not set directly in build.gradle(.kts).")
    if min_sdk is not None and target_sdk is not None and min_sdk > target_sdk:
        issues.append(f"{rel(m) or '.'}: minSdk ({min_sdk}) is higher than targetSdk ({target_sdk}).")
    if target_sdk is not None and compile_sdk is not None and target_sdk > compile_sdk:
        notes.append(f"{rel(m) or '.'}: targetSdk ({target_sdk}) is higher than compileSdk ({compile_sdk}).")

    manifest = os.path.join(m, "src", "main", "AndroidManifest.xml")
    if not os.path.exists(manifest):
        issues.append(f"{rel(manifest)} is missing.")
    else:
        check_manifest(manifest, target_sdk)

    # Validate google-services.json presence & JSON syntax when Google Services plugin is used.
    gs_paths = [os.path.join(m, p, "google-services.json") for p in ("", "src/main", "src/release")]
    existing_gs = [p for p in gs_paths if os.path.exists(p)]
    for gp in existing_gs:
        check_json_file(gp)
    if re.search(r"com\.google\.gms\.google-services|google\.services|googleServices", build_text) and not existing_gs:
        (notes if re.search(r"MissingGoogleServicesStrategy\.(WARN|IGNORE)|servicesJSON|file\(['\"]google-services\.json", build_text) else issues).append(
            f"{rel(m) or '.'}: the Google Services (Firebase) plugin is applied but google-services.json is missing. Add it from the Firebase console."
        )

if os.path.exists(os.path.join(root, "gradlew")) and not os.path.exists(os.path.join(root, "gradle", "wrapper", "gradle-wrapper.jar")):
    notes.append("gradlew exists but gradle/wrapper/gradle-wrapper.jar is missing; the builder will provide Gradle itself.")

sources = list(walk((".kt", ".java")))
for p in sources:
    balance(p)

# Validate XML syntax of app resource files and collect resource names.
res_names = {}
for m in app_modules:
    for d, _, files in os.walk(os.path.join(m, "src")):
        base = os.path.basename(d)
        kind = base.split("-")[0]
        is_res = os.sep + "res" + os.sep in d + os.sep
        if is_res:
            for f in files:
                if f.endswith(".xml"):
                    check_xml_file(os.path.join(d, f))
        if is_res and kind in ("layout", "drawable", "mipmap", "menu", "xml", "raw", "font", "anim", "navigation"):
            for f in files:
                res_names.setdefault(kind, set()).add(f.split(".")[0])
        if is_res and kind == "values":
            for f in files:
                for t, n in re.findall(r'<(string|color|dimen|style|integer|bool|array|string-array|plurals)\s+name="([^"]+)"', read(os.path.join(d, f))):
                    k = {"string-array": "array", "plurals": "plurals"}.get(t, t)
                    res_names.setdefault(k, set()).add(n.replace(".", "_"))

# Check for unresolved Git merge conflict markers across key project files.
xml_files = list(walk((".xml",)))
check_merge_conflicts(sources + gradle_files + xml_files + ([libs_toml] if os.path.exists(libs_toml) else []))

LIB_RES = re.compile(r"^(abc_|mtrl_|material_|design_|m3_|notification_|ic_launcher|exo_|common_google|googleg_|com_facebook|rn_|catalyst_|redbox_|splashscreen)")
if app_modules and os.environ.get("TYPE", "gradle") == "gradle":
    missing = set()
    for p in sources:
        for k, n in re.findall(r"(?<![\w.])R\.(layout|drawable|mipmap|string|color|menu|raw)\.(\w+)", read(p)):
            if n not in res_names.get(k, set()) and not LIB_RES.match(n):
                missing.add((rel(p), k, n))
    for p in xml_files:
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
