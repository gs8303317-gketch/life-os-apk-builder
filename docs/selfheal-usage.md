# Self-heal usage (measured 24 Oct 2026)

Source: the logs of all 75 builder runs kept by GitHub Actions (15–24 Oct 2026).
55 runs produced a signed APK, 20 did not.

A fix "rescued" a build when the build failed first, the fix ran, and the same run then
produced a signed APK.

| Fix | Runs where it ran | Rescued a build | Decision |
|---|---|---|---|
| More memory for Gradle (after OutOfMemoryError) | 3 | 2 (Gradle app, web app) | Keep: one retry with more memory via the command line, no file edits |
| No Gradle wrapper → pick Gradle by AGP | 20 | used by 13 successful builds | Keep |
| Missing AGP version → default AGP/Kotlin (not pasted code) | 4 | 3 | Keep (minimal) |
| `npm install --legacy-peer-deps` after a failed install | 1 | 1 | Keep |
| Flutter: Dart 2 project → Flutter 3.7.12 (+ widen pre-2.12 bound) | 2 | 1 | Keep, chosen up front from pubspec |
| Expo: missing template colours in the generated project | 1 | 1 | Keep (generated projects only) |
| Wrapper jar missing → download the wrapper's Gradle version | 1 | 1 (works) | Keep |
| Android SDK platform install | 2 | runs went on and passed | Keep |
| Auto-fix of source code | 2 | 2, both pasted code (feature removed) | Remove |
| Pasted code scaffold | 9 | pasted code only | Remove |
| Clean retry with `--refresh-dependencies` | 4 | 0 | Remove |
| JDK switching (21/17/11) | 3 | 0 | Remove |
| Flutter "try another version" loop | 5 | 0 | Remove |
| Expo `install --fix`, other Node version, regenerate | 3 | 0 | Remove |
| Overriding the project's wrapper version | 0 | 0 | Remove (always use the wrapper) |
| Gradle version cycling, mirrors/jitpack, Kotlin check suppression, signing-line deletion, minSdk raise, NDK, v1-embedding regeneration, Capacitor webDir rewrite, Node module auto-install | 0 | 0 | Remove |

Outcomes by project type: Gradle 23 ok / 10 failed, build_apk.sh script 10 / 1,
Flutter 5 / 2, React Native/Expo 5 / 4, web 5 / 0, Life OS web app 3 / 1, web build 2 / 0,
Capacitor 1 / 0, Cordova 1 / 0, not detected 0 / 2.
Failed Gradle runs: 8 compile errors in the app's own code (mostly pasted code), 1 out of memory
(GC thrashing; the old fix order tried a refreshed-dependency retry instead and stopped), 1 stopped
before building. Failed Expo runs: 2 resource-link errors in the generated project, 1 JS bundle error.
