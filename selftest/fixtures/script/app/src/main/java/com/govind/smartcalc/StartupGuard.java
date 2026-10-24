package com.govind.smartcalc;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.PrintWriter;
import java.io.StringWriter;

/** A dependency-free last line of defence for synchronous launcher failures. */
final class StartupGuard {
    private static final int MAX_REPORT_CHARS = 12_000;

    private StartupGuard() {}

    static void show(Activity activity, Throwable failure) {
        String report = report(activity, failure);
        persist(activity, report);
        try {
            int pad = dp(activity, 20);
            LinearLayout page = new LinearLayout(activity);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(pad, pad, pad, pad);
            page.setBackgroundColor(Color.rgb(8, 9, 12));

            TextView title = text(activity, "Govind Smart Calculator", 24, Color.WHITE);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            page.addView(title);

            TextView message = text(activity,
                    "Startup recovery mode\n\nThe app caught a launch error instead of closing. Copy the diagnostic below and send it for an exact fix.",
                    16, Color.rgb(210, 216, 225));
            message.setPadding(0, dp(activity, 14), 0, dp(activity, 18));
            page.addView(message);

            TextView detail = text(activity, compact(failure), 13, Color.rgb(255, 150, 158));
            detail.setTypeface(Typeface.MONOSPACE);
            detail.setTextIsSelectable(true);
            detail.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
            detail.setBackgroundColor(Color.rgb(27, 30, 36));
            page.addView(detail, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            Button copy = new Button(activity);
            copy.setText("Copy diagnostic");
            copy.setAllCaps(false);
            copy.setTextSize(16);
            copy.setOnClickListener(view -> {
                ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Startup diagnostic", report));
                Toast.makeText(activity, "Diagnostic copied", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 54));
            buttonParams.topMargin = dp(activity, 18);
            page.addView(copy, buttonParams);

            ScrollView scroll = new ScrollView(activity);
            scroll.setFillViewport(true);
            scroll.addView(page, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            activity.setContentView(scroll);
        } catch (Throwable ignored) {
            // Android will use its normal crash handling if even the minimal recovery UI cannot be drawn.
        }
    }

    private static TextView text(Context context, String value, float size, int color) {
        TextView text = new TextView(context);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setGravity(Gravity.START);
        return text;
    }

    private static String compact(Throwable failure) {
        if (failure == null) return "Unknown startup error";
        String message = failure.getMessage();
        return failure.getClass().getName() + (message == null || message.trim().isEmpty() ? "" : "\n" + message.trim());
    }

    private static String report(Context context, Throwable failure) {
        StringWriter writer = new StringWriter();
        PrintWriter printer = new PrintWriter(writer);
        printer.println("Govind Smart Calculator " + AppInfo.versionName(context) + " startup diagnostic");
        printer.println("Android API: " + android.os.Build.VERSION.SDK_INT);
        printer.println("Device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
        if (failure == null) printer.println("Unknown startup error");
        else failure.printStackTrace(printer);
        printer.flush();
        String value = writer.toString();
        return value.length() <= MAX_REPORT_CHARS ? value : value.substring(0, MAX_REPORT_CHARS) + "\n[truncated]";
    }

    private static void persist(Context context, String report) {
        try {
            context.getSharedPreferences("startup_diagnostics", Context.MODE_PRIVATE)
                    .edit().putString("last_report", report).putLong("last_time", System.currentTimeMillis()).apply();
        } catch (RuntimeException ignored) {
            // The visible recovery screen still contains the compact error.
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
