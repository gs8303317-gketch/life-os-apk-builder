package com.govind.smartcalc;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

final class AppInfo {
    private AppInfo() {}

    static String versionName(Context context) {
        if (context == null) return "unknown";
        try {
            PackageInfo info;
            if (Build.VERSION.SDK_INT >= 33) {
                info = context.getPackageManager().getPackageInfo(
                        context.getPackageName(), PackageManager.PackageInfoFlags.of(0));
            } else {
                info = legacyPackageInfo(context);
            }
            return info.versionName == null || info.versionName.trim().isEmpty()
                    ? "unknown" : info.versionName.trim();
        } catch (PackageManager.NameNotFoundException | RuntimeException failure) {
            return "unknown";
        }
    }

    @SuppressWarnings("deprecation")
    private static PackageInfo legacyPackageInfo(Context context)
            throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
    }
}
