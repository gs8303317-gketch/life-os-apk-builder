package com.govind.smartcalc;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.govind.smartcalc.data.CalcDb;
import com.govind.smartcalc.model.HistoryEntry;
import com.govind.smartcalc.model.Tool;
import com.govind.smartcalc.model.ToolRegistry;
import com.govind.smartcalc.math.Numbers;

import java.math.BigDecimal;
import com.govind.smartcalc.ui.I18n;
import com.govind.smartcalc.ui.Ui;

public abstract class BaseActivity extends Activity {
    protected Ui.Palette palette;
    protected LinearLayout page;
    protected LinearLayout rootLayout;
    protected ScrollView pageScroll;
    private String appliedTheme;
    private String appliedLanguage;

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(I18n.localizedContext(newBase));
    }

    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle savedInstanceState) {
        String theme = setting("theme", "AMOLED");
        appliedTheme = theme;
        appliedLanguage = setting("language", "Hinglish");
        setTheme("Light".equals(theme) ? R.style.AppThemeLight : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        palette = Ui.colors(this);
        configureWindow(theme);
    }

    @SuppressWarnings("deprecation")
    private void configureWindow(String theme) {
        try {
            Window window = getWindow();
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setNavigationBarContrastEnforced(false);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            WindowInsetsController controller = window.getInsetsController();
            int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance("Light".equals(theme) ? lightBars : 0, lightBars);
        } catch (RuntimeException | LinkageError ignored) {
            // Some OEM Android builds have incomplete edge-to-edge implementations; default window behavior is safe.
        }
    }

    @Override protected void onResume() {
        super.onResume();
        String theme = setting("theme", "AMOLED");
        String language = setting("language", "Hinglish");
        if (!theme.equals(appliedTheme) || !language.equals(appliedLanguage)) recreate();
    }

    protected LinearLayout scrollPage(String title, String subtitle, boolean back, boolean bottomNav) {
        LinearLayout root = Ui.vertical(this); rootLayout = root; root.setBackgroundColor(palette.bg); root.addView(topBar(title, subtitle, back));
        ScrollView scroll = new ScrollView(this); pageScroll = scroll; scroll.setFillViewport(true); scroll.setClipToPadding(false); scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        page = Ui.vertical(this); page.setPadding(Ui.dp(this,16), Ui.dp(this,8), Ui.dp(this,16), Ui.dp(this,28));
        int availableWidth = getResources().getDisplayMetrics().widthPixels, maxContentWidth = Ui.dp(this,720); ScrollView.LayoutParams pageParams = new ScrollView.LayoutParams(availableWidth > maxContentWidth ? maxContentWidth : Ui.MATCH, Ui.WRAP); pageParams.gravity = Gravity.CENTER_HORIZONTAL; scroll.addView(page, pageParams);
        root.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        if (bottomNav) root.addView(bottomBar(""));
        safeContentView(root); return page;
    }

    protected void safeContentView(View root) {
        int left=root.getPaddingLeft(),top=root.getPaddingTop(),right=root.getPaddingRight(),bottom=root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((view,insets)->{
            try {
                Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                Insets gestures=insets.getInsets(WindowInsets.Type.systemGestures());
                Insets ime=insets.getInsets(WindowInsets.Type.ime());
                int safeBottom=Math.max(Math.max(bars.bottom,gestures.bottom),ime.bottom);
                view.setPadding(left+bars.left,top+bars.top,right+bars.right,bottom+safeBottom);
            } catch (RuntimeException | LinkageError ignored) {
                view.setPadding(left,top,right,bottom);
            }
            return insets;
        });
        setContentView(root); root.requestApplyInsets();
    }

    protected LinearLayout topBar(String title, String subtitle, boolean back) {
        LinearLayout bar = Ui.horizontal(this); bar.setPadding(Ui.dp(this,12), Ui.dp(this,8), Ui.dp(this,14), Ui.dp(this,7)); bar.setBackgroundColor(palette.bg);
        if (back) {
            Button button = Ui.secondary(this, "‹"); button.setTextSize(30); button.setContentDescription("Back"); button.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this,48), Ui.dp(this,48))); button.setOnClickListener(v -> finish()); bar.addView(button);
        }
        LinearLayout labels = Ui.vertical(this); labels.setPadding(Ui.dp(this, back ? 12 : 6),0,0,0);
        TextView heading = Ui.text(this, title, 21, palette.text); heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD); labels.addView(heading);
        if (subtitle != null && !subtitle.isEmpty()) labels.addView(Ui.text(this, subtitle, 12, palette.muted));
        bar.addView(labels, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        if (back && !(this instanceof ToolListActivity)) {
            Button history = Ui.secondary(this, "History"); history.setTextSize(12); history.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this,82),Ui.dp(this,44)));
            history.setOnClickListener(v -> { Intent intent = new Intent(this,HistoryActivity.class); intent.putExtra("filter_tool", inferredTool()); startReusable(intent); }); bar.addView(history);
        }
        return bar;
    }

    private String inferredTool() {
        if (this instanceof MarketActivity) return "market";
        if (this instanceof CalculatorActivity) return "calculator";
        if (this instanceof PercentageActivity) return "percentage";
        if (this instanceof ConverterActivity) return "converter";
        String requested = getIntent().getStringExtra("tool");
        if (requested != null && !requested.isEmpty()) return requested;
        if (this instanceof DateCalculatorActivity) return "age";
        if (this instanceof FinanceActivity) return "discount";
        if (this instanceof UtilityActivity) return "average";
        return "all";
    }

    protected LinearLayout bottomBar(String selected) {
        if (selected == null || selected.isEmpty()) {
            if (this instanceof MainActivity) selected = "home";
            else if (this instanceof SettingsActivity) selected = "settings";
            else if (this instanceof HistoryActivity) selected = getIntent().getBooleanExtra("favorites", false) ? "favorites" : "history";
        }
        LinearLayout nav = Ui.horizontal(this); nav.setPadding(Ui.dp(this,8),Ui.dp(this,4),Ui.dp(this,8),Ui.dp(this,6)); nav.setBackgroundColor(palette.surface);
        addNav(nav, "Home", R.drawable.ic_nav_home, MainActivity.class, false, "home".equals(selected));
        addNav(nav, "History", R.drawable.ic_nav_history, HistoryActivity.class, false, "history".equals(selected));
        addNav(nav, "Favorites", R.drawable.ic_nav_favorite, HistoryActivity.class, true, "favorites".equals(selected));
        addNav(nav, "Settings", R.drawable.ic_nav_settings, SettingsActivity.class, false, "settings".equals(selected));
        return nav;
    }

    private void addNav(LinearLayout nav, String label, int iconResource, Class<?> target, boolean favorites, boolean active) {
        int itemColor = active ? palette.accent : palette.muted;
        LinearLayout item = Ui.vertical(this); item.setGravity(Gravity.CENTER); item.setClickable(true); item.setFocusable(true); item.setSelected(active); item.setContentDescription(active ? label + ", selected" : label);
        GradientDrawable surface = Ui.roundRect(this, active ? Ui.withAlpha(palette.accent, 18) : Color.TRANSPARENT, 16, 0, 0);
        item.setBackground(new RippleDrawable(ColorStateList.valueOf(Ui.withAlpha(palette.accent, 42)), surface, null));
        LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(0, Ui.dp(this,60), 1); itemParams.setMargins(Ui.dp(this,2),0,Ui.dp(this,2),0); item.setLayoutParams(itemParams);
        ImageView icon = new ImageView(this); icon.setImageResource(iconResource); icon.setColorFilter(itemColor); icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); item.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this,23),Ui.dp(this,23)));
        TextView text = Ui.text(this,label,11,itemColor); text.setGravity(Gravity.CENTER); text.setPadding(0,Ui.dp(this,2),0,0); if(active) text.setTypeface(Typeface.DEFAULT,Typeface.BOLD); text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); item.addView(text);
        item.setOnClickListener(v -> {
            Intent intent = new Intent(this, target);
            if (favorites) intent.putExtra("favorites", true);
            if (target == MainActivity.class) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            else intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
        });
        nav.addView(item);
    }

    protected void section(String title, String subtitle) {
        page.addView(Ui.space(this, 18)); TextView heading = Ui.heading(this, title); page.addView(heading);
        if (subtitle != null) { TextView text = Ui.text(this, subtitle, 13, palette.muted); text.setPadding(0,Ui.dp(this,3),0,Ui.dp(this,10)); page.addView(text); }
    }

    protected void field(LinearLayout parent, String label, View input) {
        parent.addView(Ui.label(this, label), Ui.margins(this, Ui.MATCH, Ui.WRAP, 2, 10, 2, 6)); parent.addView(input);
    }

    protected void save(String tool, String title, String detail, String result) {
        CalcDb.get(this).addAsync(new HistoryEntry(tool, title, detail, result), null);
    }

    protected String fmt(double value) { return Numbers.format(value, getSharedPreferences("settings",0).getInt("precision",4)); }
    protected String fmt(BigDecimal value) { return Numbers.format(value, getSharedPreferences("settings",0).getInt("precision",4)); }
    protected String money(BigDecimal value) { return Numbers.money(value); }

    protected void error(Exception error) { Toast.makeText(this, error.getMessage() == null ? "Please check the entered values" : error.getMessage(), Toast.LENGTH_LONG).show(); }
    protected void message(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }

    protected void copy(String label, String value) {
        ClipboardManager manager = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) { message("Clipboard is unavailable"); return; }
        manager.setPrimaryClip(ClipData.newPlainText(label, value)); message("Copied");
    }

    private String setting(String key, String fallback) {
        try {
            String value = getSharedPreferences("settings", 0).getString(key, fallback);
            return value == null ? fallback : value;
        } catch (ClassCastException corruptValue) {
            getSharedPreferences("settings", 0).edit().remove(key).apply();
            return fallback;
        }
    }

    protected void openTool(String id) {
        Class<?> target;
        if ("market".equals(id)) target = MarketActivity.class;
        else if ("calculator".equals(id)) target = CalculatorActivity.class;
        else if ("percentage".equals(id)) target = PercentageActivity.class;
        else if ("age".equals(id) || "date".equals(id)) target = DateCalculatorActivity.class;
        else if ("discount".equals(id) || "profit".equals(id) || "emi".equals(id) || "interest".equals(id) || "compound".equals(id) || "split".equals(id)) target = FinanceActivity.class;
        else if ("converter".equals(id)) target = ConverterActivity.class;
        else target = UtilityActivity.class;
        Intent intent = new Intent(this, target); intent.putExtra("tool", id); startReusable(intent);
    }

    protected void startReusable(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }

    protected View toolRow(Tool tool) {
        LinearLayout card = Ui.card(this); card.setOrientation(LinearLayout.HORIZONTAL); card.setGravity(Gravity.CENTER_VERTICAL); card.setClickable(true); card.setFocusable(true);
        card.addView(Ui.badge(this, tool.badge), new LinearLayout.LayoutParams(Ui.dp(this,56),Ui.dp(this,48)));
        LinearLayout text = Ui.vertical(this); text.setPadding(Ui.dp(this,14),0,Ui.dp(this,8),0); TextView title = Ui.text(this, tool.title, 16, palette.text); title.setTypeface(Typeface.DEFAULT,Typeface.BOLD); text.addView(title); text.addView(Ui.text(this, tool.subtitle, 12, palette.muted)); card.addView(text,new LinearLayout.LayoutParams(0,Ui.WRAP,1));
        TextView arrow=Ui.text(this,"›",28,palette.muted); card.addView(arrow); card.setOnClickListener(v->openTool(tool.id)); card.setLayoutParams(Ui.margins(this,Ui.MATCH,Ui.WRAP,0,0,0,10)); return card;
    }
}
