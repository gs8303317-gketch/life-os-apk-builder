#!/usr/bin/env python3
"""Run: python3 test_autofix.py"""
import os, subprocess, sys, tempfile
from autofix import fix_code, fix_xml
fails = 0
def check(name, cond):
    global fails
    print(("PASS " if cond else "FAIL ") + name); fails += 0 if cond else 1
KT = 'package a\n\nimport android.os.Bundle\n\nclass Main {\n    fun a() {\n        val s = "x { y"\n        // } comment\n    }\n}\n'
t, f = fix_code(KT + "}\n", "M.kt"); check("extra trailing } removed", t == KT and "removed extra }" in f[-1] and "line 11" in f[-1])
t, f = fix_code(KT + "}\n}\n", "M.kt"); check("two extra } removed", t == KT and len(f) == 2)
t, f = fix_code(KT.rstrip()[:-1].rstrip() + "\n", "M.kt"); check("missing final } added", t == KT and "added the missing final }" in f[0])
t, f = fix_code(KT.replace('"x { y"', '\u201cHello\u201d'), "M.kt"); check("smart quotes replaced", t is not None and '"Hello"' in t and "smart quotes" in f[0])
t, f = fix_code("```kotlin\n" + KT + "```\nCopy code\n", "M.kt"); check("fence + Copy code leftovers removed", t == KT and len(f) == 3)
t, f = fix_code(KT.replace("class Main", "\u200bclass\u00a0Main"), "M.kt"); check("invisible chars / NBSP in code", t == KT)
t, f = fix_code(KT.replace('"x { y"', '"a\u00a0b"'), "M.kt"); check("NBSP inside a string is kept", t is None)
t, f = fix_code(KT.replace("import android.os.Bundle\n", "import android.os.Bundle\nimport android.os.Bundle\n").replace("package a\n", "package a\npackage a\n"), "M.kt"); check("duplicate package/import removed", t == KT and len(f) == 2)
t, f = fix_code(KT.rstrip("\n"), "M.kt"); check("missing final newline", t == KT)
t, f = fix_code(KT, "M.kt"); check("clean file untouched", t is None and not f)
# Must NOT fix: truncated logic
trunc = 'package a\nclass Main {\n    fun a() {\n        go()\n    }\n    fun b() {\n        if (x) {\n            y()\n        }\n'
t, f = fix_code(trunc, "M.kt"); check("truncated (2 missing) not fixed", t is None or "}" not in "".join(f))
t, f = fix_code('package a\nclass Main {\n    fun a() {\n        val x =\n', "M.kt"); check("cut mid-statement not fixed", t is None or not any("brace" in x or "}" in x for x in f))
t, f = fix_code('package a\nclass Main {\n    fun a() {\n        go()\n    }\n    fun b() {\n        go()\n', "M.kt"); check("missing } inside a method (last line not a }) not fixed", t is None or not any("}" in x for x in f))
t, f = fix_code('package a\nclass Main {\n    fun a() { }\n}}\n    fun b() { }\n}\n', "M.kt"); check("extra } in the middle not fixed", t is None or not any("extra" in x for x in f))
XML = '<?xml version="1.0" encoding="utf-8"?>\n<LinearLayout xmlns:android="x">\n    <TextView android:text="a" />\n    <!-- <b> -->\n</LinearLayout>\n'
t, f = fix_xml(XML.replace("</LinearLayout>\n", ""), "a.xml"); check("XML unclosed root closed", t == XML and "closed the <LinearLayout>" in f[0])
t, f = fix_xml(XML.replace("    <TextView android:text=\"a\" />", "    <FrameLayout>\n        <TextView />").replace("</LinearLayout>\n", ""), "a.xml"); check("XML with 2 open elements not fixed", t is None)
t, f = fix_xml("```xml\n" + XML + "```\n", "a.xml"); check("XML fence leftovers", t == XML)
# End to end with revert
d = tempfile.mkdtemp(); b = tempfile.mkdtemp(); os.makedirs(f"{d}/app/src/main/java/a")
p = f"{d}/app/src/main/java/a/Main.kt"; open(p, "w").write(KT + "}\n")
r = subprocess.run([sys.executable, "autofix.py", d, b], capture_output=True, text=True)
check("CLI logs 'AUTO-FIXED: app/src/main/java/a/Main.kt line 11 — removed extra }'", "AUTO-FIXED: app/src/main/java/a/Main.kt line 11 — removed extra }" in r.stdout and r.returncode == 0)
subprocess.run([sys.executable, "autofix.py", "--revert", d, b]); check("revert restores the original", open(p).read() == KT + "}\n")
sys.exit(1 if fails else 0)
