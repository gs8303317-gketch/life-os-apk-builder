#!/usr/bin/env python3
"""Native polish for a Life OS web app wrapped with Capacitor (builder TEMPORARY copy only).
Full screen without an action bar, status/navigation bar and splash colours from the web app,
Android back goes back in the web history and exits on the first page. External links already
open in the browser (Capacitor sends other hosts to the system). Usage: webapp.py <android_dir> <config.json>"""
import json, os, re, sys

android, cfg = sys.argv[1], json.load(open(sys.argv[2]))
HEX = re.compile(r"^#[0-9a-fA-F]{6}$")
theme = cfg.get("theme") if HEX.match(str(cfg.get("theme", ""))) else "#111111"
bg = cfg.get("background") if HEX.match(str(cfg.get("background", ""))) else "#ffffff"
light = lambda h: (0.299 * int(h[1:3], 16) + 0.587 * int(h[3:5], 16) + 0.114 * int(h[5:7], 16)) > 160
main = os.path.join(android, "app", "src", "main")
res = os.path.join(main, "res")

open(os.path.join(res, "values", "lifeos_webapp_colors.xml"), "w").write(
    f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="lifeos_theme">{theme}</color>\n    <color name="lifeos_splash">{bg}</color>\n</resources>\n')

styles = os.path.join(res, "values", "styles.xml")
s = open(styles, encoding="utf-8").read()
bars = ('<item name="android:statusBarColor">@color/lifeos_theme</item>'
        '<item name="android:navigationBarColor">@color/lifeos_theme</item>'
        f'<item name="android:windowLightStatusBar">{"true" if light(theme) else "false"}</item>'
        '<item name="android:windowBackground">@color/lifeos_splash</item>')
def add(style, extra):
    global s
    s = re.sub(rf'(<style name="{re.escape(style)}"[^>]*>)', lambda m: m.group(1) + extra, s, count=1)
add("AppTheme.NoActionBar", bars)
# Splash: plain background colour instead of the default Capacitor image.
s = re.sub(r'(<style name="AppTheme.NoActionBarLaunch"[^>]*>)(.*?)(</style>)',
           lambda m: m.group(1) + re.sub(r'<item name="android:background">[^<]*</item>', '', m.group(2)) + '<item name="android:background">@color/lifeos_splash</item><item name="windowSplashScreenBackground">@color/lifeos_splash</item>' + bars + m.group(3), s, count=1, flags=re.S)
open(styles, "w", encoding="utf-8").write(s)

acts = [os.path.join(d, f) for d, _, fs in os.walk(os.path.join(main, "java")) for f in fs if f == "MainActivity.java"]
if not acts: sys.exit("MainActivity.java not found")
act = acts[0]
pkg = re.search(r"^package\s+([\w.]+);", open(act).read(), re.M).group(1)
open(act, "w").write(f'''package {pkg};

import android.graphics.Color;
import android.os.Bundle;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {{
    @Override
    public void onCreate(Bundle savedInstanceState) {{
        super.onCreate(savedInstanceState);
        int bar = Color.parseColor("{theme}");
        getWindow().setStatusBarColor(bar);
        getWindow().setNavigationBarColor(bar);
        WindowInsetsControllerCompat c = new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        c.setAppearanceLightStatusBars({"true" if light(theme) else "false"});
        c.setAppearanceLightNavigationBars({"true" if light(theme) else "false"});
        if (getBridge() != null) getBridge().getWebView().setBackgroundColor(Color.parseColor("{bg}"));
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {{
            @Override
            public void handleOnBackPressed() {{
                WebView w = getBridge() != null ? getBridge().getWebView() : null;
                if (w != null && w.canGoBack()) w.goBack();
                else finish();
            }}
        }});
    }}
}}
''')
print(f"Web app: status bar {theme}, splash {bg}, back button goes back then exits")
