package com.govind.smartcalc.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.Spinner;
import android.widget.TextView;

public final class Ui {
    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static final class Palette {
        public final int bg, surface, raised, text, muted, accent, accentText, danger, line;
        Palette(int bg, int surface, int raised, int text, int muted, int accent, int accentText, int danger, int line) {
            this.bg=bg; this.surface=surface; this.raised=raised; this.text=text; this.muted=muted; this.accent=accent; this.accentText=accentText; this.danger=danger; this.line=line;
        }
    }

    private Ui() {}

    public static Palette colors(Context context) {
        String theme;
        try { theme = context.getSharedPreferences("settings", 0).getString("theme", "AMOLED"); }
        catch (ClassCastException corruptValue) { context.getSharedPreferences("settings", 0).edit().remove("theme").apply(); theme = "AMOLED"; }
        if (theme == null) theme = "AMOLED";
        if ("Light".equals(theme)) return new Palette(Color.rgb(244,246,248), Color.WHITE, Color.rgb(235,239,243), Color.rgb(24,28,34), Color.rgb(92,101,113), Color.rgb(20,122,80), Color.WHITE, Color.rgb(190,45,55), Color.rgb(218,223,229));
        if ("Dark".equals(theme)) return new Palette(Color.rgb(17,19,23), Color.rgb(27,30,36), Color.rgb(37,41,48), Color.rgb(246,248,250), Color.rgb(164,172,184), Color.rgb(104,226,158), Color.rgb(5,37,23), Color.rgb(255,102,112), Color.rgb(54,59,67));
        return new Palette(Color.BLACK, Color.rgb(15,17,20), Color.rgb(25,28,33), Color.rgb(246,248,250), Color.rgb(158,167,180), Color.rgb(105,232,164), Color.rgb(4,39,23), Color.rgb(255,103,113), Color.rgb(45,49,56));
    }

    public static int dp(Context context, float value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }

    public static LinearLayout vertical(Context context) {
        LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); return view;
    }

    public static LinearLayout horizontal(Context context) {
        LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.HORIZONTAL); view.setGravity(Gravity.CENTER_VERTICAL); return view;
    }

    public static TextView text(Context context, String value, float size, int color) {
        TextView view = new TextView(context); view.setText(I18n.text(context,value)); view.setTextSize(size); view.setTextColor(color); view.setFontFeatureSettings("kern"); return view;
    }

    public static TextView heading(Context context, String value) {
        TextView view = text(context, value, 20, colors(context).text); view.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return view;
    }

    public static TextView label(Context context, String value) {
        TextView view = text(context, value, 13, colors(context).muted); view.setTypeface(Typeface.DEFAULT, Typeface.BOLD); view.setAllCaps(false); return view;
    }

    public static EditText edit(Context context, String hint, boolean decimal) {
        Palette p = colors(context);
        EditText edit = new EditText(context);
        edit.setHint(I18n.text(context,hint)); edit.setHintTextColor(p.muted); edit.setTextColor(p.text); edit.setTextSize(16); edit.setSingleLine(true);
        edit.setPadding(dp(context, 16), dp(context, 2), dp(context, 16), dp(context, 2));
        edit.setBackground(roundRect(context, p.raised, 14, 0, 0));
        edit.setInputType(decimal ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        if(decimal)edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(128)});
        edit.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(context, 54)));
        return edit;
    }

    public static Spinner spinner(Context context) {
        Spinner spinner = new ScrollFriendlySpinner(context); spinner.setBackground(roundRect(context, colors(context).raised, 14, 0, 0)); spinner.setPadding(dp(context, 12), 0, dp(context, 8), 0); spinner.setPopupBackgroundDrawable(roundRect(context, colors(context).surface, 12, 0, 0)); spinner.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(context, 54))); return spinner;
    }

    public static ArrayAdapter<String> adapter(Context context, String[] values) {
        final Palette palette = colors(context);
        return new ArrayAdapter<String>(context, android.R.layout.simple_spinner_dropdown_item, values) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView)super.getView(position, convertView, parent); view.setTextColor(palette.text); view.setTextSize(15); view.setPadding(dp(getContext(),14),0,dp(getContext(),10),0); return view;
            }
            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView)super.getDropDownView(position, convertView, parent); view.setTextColor(palette.text); view.setBackgroundColor(palette.surface); view.setTextSize(15); view.setPadding(dp(getContext(),18),dp(getContext(),14),dp(getContext(),18),dp(getContext(),14)); return view;
            }
        };
    }

    public static Button primary(Context context, String text) { return button(context, text, colors(context).accent, colors(context).accentText, true); }
    public static Button secondary(Context context, String text) { return button(context, text, colors(context).raised, colors(context).text, false); }
    public static Button danger(Context context, String text) { return button(context, text, Color.TRANSPARENT, colors(context).danger, false); }

    public static Button button(Context context, String text, int fill, int textColor, boolean bold) {
        Button button = new Button(context); button.setText(I18n.text(context,text)); button.setTextColor(textColor); button.setTextSize(14); button.setAllCaps(false); button.setGravity(Gravity.CENTER); button.setPadding(dp(context, 12), 0, dp(context, 12), 0); if (bold) button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable base = roundRect(context, fill, 14, 0, 0); button.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(textColor, 36)), base, null)); button.setMinHeight(0); button.setMinimumHeight(0); button.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(context, 50))); return button;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = vertical(context); card.setPadding(dp(context, 18), dp(context, 16), dp(context, 18), dp(context, 16)); card.setBackground(roundRect(context, colors(context).surface, 20, 1, colors(context).line)); return card;
    }

    public static TextView badge(Context context, String value) {
        TextView badge = text(context, value, value.length() > 3 ? 11 : 14, colors(context).accent); badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD); badge.setGravity(Gravity.CENTER); badge.setBackground(roundRect(context, withAlpha(colors(context).accent, 25), 12, 1, withAlpha(colors(context).accent, 70))); badge.setMinWidth(dp(context, 52)); badge.setMinHeight(dp(context, 44)); badge.setPadding(dp(context, 9), dp(context, 6), dp(context, 9), dp(context, 6)); return badge;
    }

    public static GradientDrawable roundRect(Context context, int color, float radiusDp, float strokeDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(color); drawable.setCornerRadius(dp(context, radiusDp)); if (strokeDp > 0) drawable.setStroke(dp(context, strokeDp), strokeColor); return drawable;
    }

    public static Space space(Context context, int heightDp) { Space space = new Space(context); space.setLayoutParams(new LinearLayout.LayoutParams(1, dp(context, heightDp))); return space; }
    public static LinearLayout.LayoutParams margins(Context context, int width, int height, int left, int top, int right, int bottom) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height); lp.setMargins(dp(context,left),dp(context,top),dp(context,right),dp(context,bottom)); return lp; }
    public static int withAlpha(int color, int alpha) { return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)); }
}
