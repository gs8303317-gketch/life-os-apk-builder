# Public Build Package Audit — v1.5.5

- Package ID preserved: `com.govind.smartcalc`
- Version preserved: `1.5.5`, version code `16`
- Original signing key removed from public source
- Signing passwords removed from build scripts
- Cloud/local builds require signing values through environment secrets
- Version, SDK levels and APK name are read from `app/version.properties`
- About screen and startup diagnostics read the installed APK version dynamically
- Unit suite contains 100 calculation assertions
- Repository-safety and offline-permission security checks are included
