# Govind Smart Calculator

A fast, private and offline calculator app for Android 12 and newer. It is a separate app with package ID `com.govind.smartcalc`.

## Privacy

- No internet permission, ads, account or analytics
- No unnecessary Android permissions
- Calculation history remains on the device
- Public source package deliberately excludes the private APK signing key

## Versioning

Release settings are stored in `app/version.properties`:

```properties
VERSION_NAME=1.5.5
VERSION_CODE=16
MIN_SDK=31
TARGET_SDK=35
COMPILE_SDK=35
BUILD_TOOLS=35.0.0
APPLICATION_ID=com.govind.smartcalc
APK_BASENAME=Govind_Smart_Calculator
```

For every update, increase `VERSION_CODE` and change `VERSION_NAME`. The app's About screen and startup diagnostic read the installed APK version automatically.

## Local build

Requires JDK 17+, the configured Android SDK platform/build-tools, and the original private signing key supplied through environment variables:

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export SIGNING_KEYSTORE=/private/path/calculator-release.jks
export SIGNING_STORE_PASSWORD='...'
export SIGNING_KEY_ALIAS='...'
export SIGNING_KEY_PASSWORD='...'
bash scripts/verify_repo_safe.sh
bash scripts/run_tests.sh
bash scripts/security_audit.sh
bash scripts/build_apk.sh
bash scripts/verify_apk.sh
```

The APK is written dynamically to `dist/Govind_Smart_Calculator_v<VERSION_NAME>.apk`.
