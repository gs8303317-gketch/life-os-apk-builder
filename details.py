#!/usr/bin/env python3
"""Applies the app details chosen in Life OS (display name, icon) to the builder's TEMPORARY copy.
The package id (applicationId) is set by a Gradle init script in build.sh. Usage: details.py <gradle_root>"""
import os, re, sys
from xml.sax.saxutils import escape

root = sys.argv[1]
label = os.environ.get("LIFEOS_LABEL", "").strip()
icon = os.environ.get("LIFEOS_ICON", "")
SKIP = {"build", ".gradle", "node_modules", ".git", "intermediates", "generated"}

def app_manifests():
    for d, dirs, fs in os.walk(root):
        dirs[:] = [x for x in dirs if x not in SKIP]
        if "AndroidManifest.xml" in fs and d.endswith(os.path.join("src", "main")):
            mod = os.path.dirname(os.path.dirname(d))
            text = "".join(open(os.path.join(mod, f), errors="replace").read() for f in ("build.gradle", "build.gradle.kts") if os.path.exists(os.path.join(mod, f)))
            if re.search(r"com\.android\.application|android\.application|application\)", text):
                yield os.path.join(d, "AndroidManifest.xml")

def set_attr(tag, name, value):
    if re.search(rf'\s{name}="[^"]*"', tag):
        return re.sub(rf'(\s{name}=)"[^"]*"', lambda m: f'{m.group(1)}"{value}"', tag)
    return tag.replace("<application", f'<application {name}="{value}"', 1)

def make_icons(res):
    from PIL import Image
    src = Image.open(icon).convert("RGBA")
    w, h = src.size; s = min(w, h)
    src = src.crop(((w - s) // 2, (h - s) // 2, (w - s) // 2 + s, (h - s) // 2 + s))
    corner = src.getpixel((2, 2))
    bg = corner[:3] if corner[3] > 200 else (255, 255, 255)
    for dens, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
        d = os.path.join(res, f"mipmap-{dens}"); os.makedirs(d, exist_ok=True)
        legacy = src.resize((px, px), Image.LANCZOS)
        legacy.save(os.path.join(d, "lifeos_ic_launcher.png"))
        mask = Image.new("L", (px * 4, px * 4), 0)
        from PIL import ImageDraw
        ImageDraw.Draw(mask).ellipse((0, 0, px * 4 - 1, px * 4 - 1), fill=255)
        rnd = Image.new("RGBA", (px, px), (0, 0, 0, 0)); rnd.paste(legacy, (0, 0), mask.resize((px, px), Image.LANCZOS))
        rnd.save(os.path.join(d, "lifeos_ic_launcher_round.png"))
        # Adaptive foreground: 108dp canvas, artwork inside the 72dp safe zone.
        fg_px = px * 108 // 48; art = px * 72 // 48
        fg = Image.new("RGBA", (fg_px, fg_px), (0, 0, 0, 0)); fg.paste(src.resize((art, art), Image.LANCZOS), ((fg_px - art) // 2,) * 2)
        fg.save(os.path.join(d, "lifeos_ic_launcher_foreground.png"))
    any_dir = os.path.join(res, "mipmap-anydpi-v26"); os.makedirs(any_dir, exist_ok=True)
    for n in ("lifeos_ic_launcher", "lifeos_ic_launcher_round"):
        open(os.path.join(any_dir, f"{n}.xml"), "w").write(
            '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@color/lifeos_ic_launcher_background"/>\n'
            '    <foreground android:drawable="@mipmap/lifeos_ic_launcher_foreground"/>\n</adaptive-icon>\n')
    vals = os.path.join(res, "values"); os.makedirs(vals, exist_ok=True)
    open(os.path.join(vals, "lifeos_icon_colors.xml"), "w").write(
        f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="lifeos_ic_launcher_background">#{bg[0]:02X}{bg[1]:02X}{bg[2]:02X}</color>\n</resources>\n')

done = False
for m in app_manifests():
    text = open(m, encoding="utf-8").read()
    match = re.search(r"<application\b[^>]*>", text)
    if not match:
        continue
    tag = match.group(0)
    if label:
        tag = set_attr(tag, "android:label", escape(label, {'"': "&quot;"}).replace("@", "\\@").replace("?", "\\?"))
        # Launcher activities can have their own label, which Android shows instead.
        text = re.sub(r'(<activity\b(?:(?!>).)*?)\sandroid:label="[^"]*"((?:(?!>).)*>(?:(?!</activity>).)*android\.intent\.category\.LAUNCHER)', r"\1\2", text, flags=re.S)
        print(f"==> App details: display name set to \"{label}\" (build copy only)")
    if icon and os.path.exists(icon):
        try:
            make_icons(os.path.join(os.path.dirname(m), "res"))
            tag = set_attr(set_attr(tag, "android:icon", "@mipmap/lifeos_ic_launcher"), "android:roundIcon", "@mipmap/lifeos_ic_launcher_round")
            print("==> App details: icon applied (mdpi to xxxhdpi, round and adaptive icons; build copy only)")
        except Exception as e:  # noqa: BLE001
            print(f"==> App details: could not use the icon ({e}); keeping the project's icon")
    text = text.replace(match.group(0), tag, 1)
    open(m, "w", encoding="utf-8").write(text)
    done = True
    break
if (label or icon) and not done:
    print("==> App details: no Android app manifest found, so the display name and icon were not changed")
