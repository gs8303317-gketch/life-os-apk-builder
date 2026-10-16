#!/usr/bin/env python3
"""For apps assembled from pasted code: create standard Gradle files that are missing.
Runs only in the builder's temporary copy and only writes files that do not exist."""
import json, os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else "."
plan_path = os.path.join(root, ".lifeos-paste.json")
plan = json.load(open(plan_path))
os.remove(plan_path)
sc = plan.get("scaffold") or {}
ns = sc.get("namespace") if re.fullmatch(r"[A-Za-z_][\w]*(\.[A-Za-z_][\w]*)+", sc.get("namespace") or "") else "com.lifeos.app"
kotlin = bool(sc.get("kotlin"))
kts = bool(sc.get("kts"))
name = re.sub(r"[^\w -]", "", plan.get("app_name") or "App").strip() or "App"
q = (lambda s: f'"{s}"') if kts else (lambda s: f"'{s}'")

def deps():
    d = ["androidx.core:core-ktx:1.12.0" if kotlin else "androidx.core:core:1.12.0", "androidx.appcompat:appcompat:1.6.1",
         "com.google.android.material:material:1.11.0", "androidx.constraintlayout:constraintlayout:2.1.4"]
    return "\n".join(f"    implementation({q(x)})" if kts else f"    implementation {q(x)}" for x in d)

T = {
 "settings.gradle": f"""pluginManagement {{
    repositories {{
        google()
        mavenCentral()
        gradlePluginPortal()
    }}
}}
dependencyResolutionManagement {{
    repositories {{
        google()
        mavenCentral()
    }}
}}
rootProject.name = {q(name)}
include({q(':app')})
""",
 "build.gradle": "plugins {\n" + (f"    id({q('com.android.application')}) version {q('8.2.2')} apply false\n" if kts else "    id 'com.android.application' version '8.2.2' apply false\n")
   + ((f"    id({q('org.jetbrains.kotlin.android')}) version {q('1.9.22')} apply false\n" if kts else "    id 'org.jetbrains.kotlin.android' version '1.9.22' apply false\n") if kotlin else "") + "}\n",
 "app/build.gradle": "plugins {\n" + (f"    id({q('com.android.application')})\n" if kts else "    id 'com.android.application'\n")
   + ((f"    id({q('org.jetbrains.kotlin.android')})\n" if kts else "    id 'org.jetbrains.kotlin.android'\n") if kotlin else "") + "}\n\n"
   + ("android {\n" + (f'    namespace = "{ns}"\n    compileSdk = 34\n    defaultConfig {{\n        applicationId = "{ns}"\n        minSdk = 24\n        targetSdk = 34\n        versionCode = 1\n        versionName = "1.0"\n    }}\n    compileOptions {{\n        sourceCompatibility = JavaVersion.VERSION_17\n        targetCompatibility = JavaVersion.VERSION_17\n    }}\n'
        if kts else f"    namespace '{ns}'\n    compileSdk 34\n    defaultConfig {{\n        applicationId '{ns}'\n        minSdk 24\n        targetSdk 34\n        versionCode 1\n        versionName '1.0'\n    }}\n    compileOptions {{\n        sourceCompatibility JavaVersion.VERSION_17\n        targetCompatibility JavaVersion.VERSION_17\n    }}\n")
      + (("    kotlinOptions {\n        jvmTarget = \"17\"\n    }\n") if kotlin else "") + "}\n\n")
   + "dependencies {\n" + deps() + "\n}\n",
 "gradle.properties": "org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\nandroid.nonTransitiveRClass=true\n" + ("kotlin.code.style=official\n" if kotlin else ""),
}
made = []
for base, text in T.items():
    names = [base] if base == "gradle.properties" else [base, base + ".kts"]
    if any(os.path.exists(os.path.join(root, n)) for n in names):
        continue
    target = base + (".kts" if kts and base != "gradle.properties" else "")
    os.makedirs(os.path.dirname(os.path.join(root, target)) or root, exist_ok=True)
    open(os.path.join(root, target), "w").write(text)
    made.append(target)
print("==> Pasted code: " + (f"{plan.get('files', 0)} pasted files")
      + (f"; created missing standard files in the build copy only: {', '.join(made)}" if made else "; no standard files were missing"))
