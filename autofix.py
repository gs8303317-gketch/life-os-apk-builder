#!/usr/bin/env python3
"""Auto-fix small, unambiguous mistakes in the builder's TEMPORARY copy of a project.

Usage: autofix.py <root> <backup_dir>     apply fixes, save originals in backup_dir; exit 0 if anything changed
       autofix.py --revert <root> <backup_dir>   put the original files back

Only mechanical slips are touched (copy leftovers, invisible characters, smart quotes in code,
duplicate package/import lines, extra closing braces at the very end, one missing final brace when
the file clearly ends at a complete statement, an unclosed XML root at the end). Anything that
could be missing logic is left alone. The uploaded project itself is never changed.
"""
import os, re, shutil, sys

CODE_EXT = (".kt", ".java", ".kts", ".gradle")
SKIP = {"build", ".gradle", "node_modules", ".git", ".idea", ".cxx"}
INVISIBLE = re.compile("[\u200b\u200c\u200d\u2060\ufeff]")
FENCE = re.compile(r"^\s*(```+|~~~+)[\w+#.-]*\s*$|^\s*(Copy code|Copy|Copied!?)\s*$")


def scan(text):
    """Marks every character as code (True) or string/char/comment (False). Kotlin/Java/Groovy."""
    n, i = len(text), 0
    code = [True] * n
    while i < n:
        c = text[i]
        if text.startswith('"""', i):
            j = text.find('"""', i + 3); j = n if j < 0 else j + 3
        elif c == '"' or c == "'":
            j = i + 1
            while j < n and text[j] != c and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
        elif text.startswith("//", i):
            j = text.find("\n", i); j = n if j < 0 else j
        elif text.startswith("/*", i):
            j = text.find("*/", i + 2); j = n if j < 0 else j + 2
        else:
            i += 1; continue
        for k in range(i, j):
            code[k] = False
        i = j
    return code


def line_of(text, idx):
    return text.count("\n", 0, idx) + 1


def fix_code(text, rel):
    fixes = []
    orig = text
    # 1. Copy leftovers: markdown fences / "Copy code" lines at the start or end of the file only.
    lines = text.split("\n")
    def strip_edge(lines, from_end):
        removed = 0
        rng = range(len(lines) - 1, -1, -1) if from_end else range(len(lines))
        for k in rng:
            if not lines[k].strip():
                continue
            if FENCE.match(lines[k]):
                fixes.append(f"line {k + 1} — removed leftover '{lines[k].strip()}' line")
                lines[k] = None; removed += 1
                continue
            break
        return [l for l in lines if l is not None]
    lines = strip_edge(strip_edge(lines, False), True)
    text = "\n".join(lines)
    # 2. Invisible characters and no-break spaces in code (string contents are left alone).
    code = scan(text)
    out, count, first = [], 0, None
    for i, ch in enumerate(text):
        if code[i] and (INVISIBLE.match(ch) or ch == "\u00a0"):
            count += 1; first = first or line_of(text, i)
            out.append(" " if ch == "\u00a0" else "")
        else:
            out.append(ch)
    if count:
        text = "".join(out); fixes.append(f"line {first} — removed {count} invisible character{'s' if count > 1 else ''}")
    # 3. Smart quotes used as string quotes: only on lines with a matched pair and no straight quote.
    new_lines = []
    for k, l in enumerate(text.split("\n")):
        if ("\u201c" in l or "\u201d" in l) and '"' not in l and l.count("\u201c") == l.count("\u201d") and not l.lstrip().startswith(("//", "*", "/*")):
            new_lines.append(l.replace("\u201c", '"').replace("\u201d", '"')); fixes.append(f"line {k + 1} — replaced smart quotes “ ” with \"")
        else:
            new_lines.append(l)
    text = "\n".join(new_lines)
    # 4. Duplicate package / import lines.
    seen, kept = set(), []
    pkg_seen = False
    for k, l in enumerate(text.split("\n")):
        s = l.strip().rstrip(";").strip()
        if re.match(r"^package\s+[\w.]+$", s):
            if pkg_seen and s in seen:
                fixes.append(f"line {k + 1} — removed duplicate '{s}'"); continue
            pkg_seen = True; seen.add(s)
        elif re.match(r"^import\s+[\w.*]+(\s+as\s+\w+)?$", s):
            if s in seen:
                fixes.append(f"line {k + 1} — removed duplicate '{s}'"); continue
            seen.add(s)
        kept.append(l)
    text = "\n".join(kept)
    # 5. Braces / brackets / parentheses.
    for o, c in (("{", "}"), ("(", ")"), ("[", "]")):
        code = scan(text)
        depth, low = 0, 0
        for i, ch in enumerate(text):
            if not code[i]: continue
            if ch == o: depth += 1
            elif ch == c:
                depth -= 1; low = min(low, depth)
        if depth < 0:
            # Extra closers: fixable only if every extra one sits alone at the very end of the file.
            extra = -depth
            ls = text.rstrip().split("\n")
            tail = []
            while ls and ls[-1].strip() == c and len(tail) < extra:
                tail.append(len(ls)); ls.pop()
            if len(tail) == extra:
                # The file must be balanced without them, never dipping below zero before.
                rest = "\n".join(ls); rc = scan(rest); d, ok = 0, True
                for i, ch in enumerate(rest):
                    if not rc[i]: continue
                    d += (ch == o) - (ch == c)
                    if d < 0: ok = False; break
                if ok and d == 0:
                    text = rest + "\n"
                    for ln in reversed(tail): fixes.append(f"line {ln} — removed extra {c}")
        elif depth == 1 and o == "{":
            # One missing final brace: the last code line must close a block, at an indent deeper than the top level.
            ls = [l for l in text.rstrip().split("\n")]
            last = next((l for l in reversed(ls) if l.strip()), "")
            top = next((l for l in ls if re.match(r"^\s*(?:(?:public|private|internal|open|abstract|final|data|sealed|enum)\s+)*(class|object|interface)\b", l)), None)
            if last.strip() == "}" and top is not None and len(last) - len(last.lstrip()) > len(top) - len(top.lstrip()) and not re.search(r"[=,(+\-*/&|.]\s*$", last):
                indent = top[: len(top) - len(top.lstrip())]
                text = text.rstrip() + "\n" + indent + "}\n"
                fixes.append(f"line {len(ls) + 1} — added the missing final }}")
    # 6. Trailing newline.
    if text and not text.endswith("\n"):
        text += "\n"
        if not fixes: fixes.append("end of file — added missing final newline")
    return (text if text != orig else None), fixes


TAG = re.compile(r"<!--[\s\S]*?-->|<!\[CDATA\[[\s\S]*?\]\]>|<\?[\s\S]*?\?>|<!DOCTYPE[^>]*>|<(/?)([\w:.-]+)[^>]*?(/?)>")


def fix_xml(text, rel):
    fixes, orig = [], text
    lines = text.split("\n")
    while lines and not lines[0].strip(): lines.pop(0)
    while lines and FENCE.match(lines[0]): fixes.append("line 1 — removed leftover fence line"); lines.pop(0)
    while lines and (not lines[-1].strip() or FENCE.match(lines[-1])):
        if lines[-1].strip(): fixes.append(f"line {len(lines)} — removed leftover '{lines[-1].strip()}' line")
        lines.pop()
    text = "\n".join(lines) + "\n"
    if INVISIBLE.search(text):
        n = len(INVISIBLE.findall(text)); text = INVISIBLE.sub("", text); fixes.append(f"removed {n} invisible character{'s' if n > 1 else ''}")
    stack, broken = [], False
    for m in TAG.finditer(text):
        if not m.group(2): continue
        if m.group(3): continue
        if m.group(1):
            if not stack or stack[-1] != m.group(2): broken = True; break
            stack.pop()
        else:
            stack.append(m.group(2))
    if not broken and len(stack) == 1 and text.rstrip().endswith(">"):
        text = text.rstrip() + f"\n</{stack[0]}>\n"
        fixes.append(f"line {text.count(chr(10))} — closed the <{stack[0]}> root element")
    return (text if text != orig else None), fixes


def files(root):
    for d, dirs, fs in os.walk(root):
        dirs[:] = [x for x in dirs if x not in SKIP]
        for f in fs:
            if f.endswith(CODE_EXT) or (f.endswith(".xml") and os.sep + "src" + os.sep in os.path.join(d, f)):
                yield os.path.join(d, f)


def apply(root, backup):
    changed = 0
    for p in files(root):
        rel = os.path.relpath(p, root)
        try:
            text = open(p, encoding="utf-8").read()
        except (UnicodeDecodeError, OSError):
            continue
        new, fixes = (fix_xml if p.endswith(".xml") else fix_code)(text, rel)
        if new is None or not fixes: continue
        dst = os.path.join(backup, rel); os.makedirs(os.path.dirname(dst), exist_ok=True); shutil.copy2(p, dst)
        open(p, "w", encoding="utf-8").write(new)
        for f in fixes: print(f"==> AUTO-FIXED: {rel} {f}"); changed += 1
    return changed


def revert(root, backup):
    for d, _, fs in os.walk(backup):
        for f in fs:
            src = os.path.join(d, f); rel = os.path.relpath(src, backup)
            shutil.copy2(src, os.path.join(root, rel))
    shutil.rmtree(backup, ignore_errors=True)


if __name__ == "__main__":
    if sys.argv[1] == "--revert":
        revert(sys.argv[2], sys.argv[3]); sys.exit(0)
    n = apply(sys.argv[1], sys.argv[2])
    if n: print(f"==> AUTO-FIX: {n} small issue{'s' if n > 1 else ''} fixed in the build copy only")
    sys.exit(0 if n else 1)
