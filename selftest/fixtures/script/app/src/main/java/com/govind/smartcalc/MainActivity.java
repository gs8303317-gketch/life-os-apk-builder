package com.govind.smartcalc;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.govind.smartcalc.data.CalcDb;
import com.govind.smartcalc.model.HistoryEntry;
import com.govind.smartcalc.model.Tool;
import com.govind.smartcalc.model.ToolRegistry;
import com.govind.smartcalc.ui.I18n;
import com.govind.smartcalc.ui.Ui;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

public final class MainActivity extends BaseActivity {
    private LinearLayout normalContent;
    private LinearLayout searchResults;
    private CalcDb.Task recentTask;
    private int recentRequest;
    private boolean startupReady;

    @Override protected void onCreate(Bundle savedInstanceState) {
        try {
            super.onCreate(savedInstanceState);
            scrollPage(getString(R.string.app_name), getString(R.string.brand_credit), false, true);
            render();
            startupReady = true;
        } catch (RuntimeException | LinkageError failure) {
            startupReady = false;
            StartupGuard.show(this, failure);
        }
    }

    @Override protected void onResume() {
        try { super.onResume(); }
        catch (RuntimeException | LinkageError failure) { startupReady=false; StartupGuard.show(this,failure); return; }
        if (startupReady && page != null) renderRecentOnly();
    }

    private void render() {
        page.removeAllViews();
        page.addView(dashboardHero());
        TextView searchLabel = Ui.text(this, getString(R.string.home_search_label), 12, palette.muted); searchLabel.setTypeface(Typeface.DEFAULT, Typeface.BOLD); searchLabel.setPadding(Ui.dp(this,4),Ui.dp(this,18),Ui.dp(this,4),Ui.dp(this,7)); page.addView(searchLabel);
        EditText search = Ui.edit(this, getString(R.string.search_calculators), false); search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)}); search.setContentDescription(getString(R.string.search_calculators)); search.setTextSize(15); search.setBackground(Ui.roundRect(this,palette.raised,17,1,palette.line)); page.addView(search);
        searchResults = Ui.vertical(this); searchResults.setVisibility(View.GONE); page.addView(searchResults, Ui.margins(this,Ui.MATCH,Ui.WRAP,0,14,0,0));
        normalContent = Ui.vertical(this); page.addView(normalContent);
        buildNormal();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { showSearch(s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
    }

    private void buildNormal() {
        normalContent.removeAllViews();
        LinearLayout quickHeader=Ui.horizontal(this);TextView quick=Ui.text(this,getString(R.string.quick_start),18,palette.text);quick.setTypeface(Typeface.DEFAULT,Typeface.BOLD);quickHeader.addView(quick,new LinearLayout.LayoutParams(0,Ui.WRAP,1));TextView most=Ui.text(this,getString(R.string.home_most_used),10,palette.accent);most.setTypeface(Typeface.DEFAULT,Typeface.BOLD);most.setLetterSpacing(0.08f);most.setGravity(Gravity.CENTER);most.setPadding(Ui.dp(this,10),Ui.dp(this,5),Ui.dp(this,10),Ui.dp(this,5));most.setBackground(Ui.roundRect(this,Ui.withAlpha(palette.accent,18),12,1,Ui.withAlpha(palette.accent,55)));quickHeader.addView(most);normalContent.addView(quickHeader,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,20,0,9));
        normalContent.addView(featured("₹/kg", getString(R.string.home_market_title), getString(R.string.home_market_subtitle), getString(R.string.open_market), "market", true));
        normalContent.addView(Ui.space(this,10));
        normalContent.addView(featured("123", getString(R.string.home_calculator_title), getString(R.string.home_calculator_subtitle), getString(R.string.open_calculator), "calculator", false));

        TextView categories = Ui.heading(this,getString(R.string.home_all_calculators)); categories.setPadding(0,Ui.dp(this,24),0,Ui.dp(this,8)); normalContent.addView(categories);
        String[] names=ToolRegistry.categories();
        for(int i=0;i<names.length;i+=2){ LinearLayout row=Ui.horizontal(this); row.setGravity(Gravity.TOP); row.addView(category(names[i]),new LinearLayout.LayoutParams(0,Ui.WRAP,1)); if(i+1<names.length) row.addView(category(names[i+1]),new LinearLayout.LayoutParams(0,Ui.WRAP,1)); normalContent.addView(row); }
        LinearLayout recentHolder=Ui.vertical(this); recentHolder.setTag("recent"); normalContent.addView(recentHolder); renderRecentOnly();
    }

    private View dashboardHero() {
        int end=blend(palette.surface,palette.accent,isLightTheme()?0.07f:0.12f);
        GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{palette.surface,end});background.setCornerRadius(Ui.dp(this,24));background.setStroke(Ui.dp(this,1),blend(palette.line,palette.accent,0.28f));
        LinearLayout hero=Ui.horizontal(this);hero.setGravity(Gravity.CENTER_VERTICAL);hero.setPadding(Ui.dp(this,18),Ui.dp(this,18),Ui.dp(this,18),Ui.dp(this,18));hero.setBackground(background);hero.setElevation(Ui.dp(this,1));
        TextView mark=Ui.text(this,getString(R.string.home_brand_mark),22,palette.accentText);mark.setTypeface(Typeface.DEFAULT,Typeface.BOLD);mark.setGravity(Gravity.CENTER);mark.setBackground(Ui.roundRect(this,palette.accent,17,0,0));hero.addView(mark,new LinearLayout.LayoutParams(Ui.dp(this,56),Ui.dp(this,56)));
        LinearLayout copy=Ui.vertical(this);copy.setPadding(Ui.dp(this,15),0,0,0);TextView eyebrow=Ui.text(this,getString(R.string.home_hero_eyebrow),10,palette.accent);eyebrow.setTypeface(Typeface.DEFAULT,Typeface.BOLD);eyebrow.setLetterSpacing(0.11f);copy.addView(eyebrow);TextView title=Ui.text(this,getString(R.string.home_hero_title),20,palette.text);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setMaxLines(2);copy.addView(title,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,3,0,0));copy.addView(Ui.text(this,getString(R.string.home_hero_status,ToolRegistry.all().size()),12,palette.muted),Ui.margins(this,Ui.MATCH,Ui.WRAP,0,4,0,0));hero.addView(copy,new LinearLayout.LayoutParams(0,Ui.WRAP,1));
        return hero;
    }

    private View featured(String badge, String title, String subtitle, String action, String tool, boolean market) {
        int accent=market?palette.accent:(isLightTheme()?Color.rgb(48,83,202):Color.rgb(116,145,255));int fill=blend(palette.surface,accent,isLightTheme()?0.055f:0.10f);int border=blend(palette.line,accent,0.32f);
        LinearLayout card=Ui.horizontal(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(Ui.dp(this,15),Ui.dp(this,14),Ui.dp(this,13),Ui.dp(this,14));card.setMinimumHeight(Ui.dp(this,88));card.setBackground(new RippleDrawable(ColorStateList.valueOf(Ui.withAlpha(accent,45)),Ui.roundRect(this,fill,21,1,border),null));card.setClickable(true);card.setFocusable(true);card.setContentDescription(action);
        TextView icon=Ui.text(this,badge,badge.length()>3?11:17,accent);icon.setTypeface(Typeface.DEFAULT,Typeface.BOLD);icon.setGravity(Gravity.CENTER);icon.setBackground(Ui.roundRect(this,Ui.withAlpha(accent,isLightTheme()?18:24),15,1,Ui.withAlpha(accent,70)));card.addView(icon,new LinearLayout.LayoutParams(Ui.dp(this,56),Ui.dp(this,52)));
        LinearLayout copy=Ui.vertical(this);copy.setPadding(Ui.dp(this,14),0,Ui.dp(this,8),0);TextView head=Ui.text(this,title,16,palette.text);head.setTypeface(Typeface.DEFAULT,Typeface.BOLD);head.setMaxLines(2);copy.addView(head);TextView detail=Ui.text(this,subtitle,12,palette.muted);detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);detail.setLineSpacing(0,1.08f);copy.addView(detail,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,3,0,0));card.addView(copy,new LinearLayout.LayoutParams(0,Ui.WRAP,1));
        TextView arrow=Ui.text(this,"›",29,accent);arrow.setGravity(Gravity.CENTER);arrow.setBackground(Ui.roundRect(this,Ui.withAlpha(accent,isLightTheme()?15:22),14,0,0));card.addView(arrow,new LinearLayout.LayoutParams(Ui.dp(this,42),Ui.dp(this,42)));card.setOnClickListener(v->openTool(tool));return card;
    }

    private View category(String name) {
        LinearLayout card=Ui.horizontal(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(Ui.dp(this,14),Ui.dp(this,13),Ui.dp(this,10),Ui.dp(this,13));card.setMinimumHeight(Ui.dp(this,74));card.setBackground(new RippleDrawable(ColorStateList.valueOf(Ui.withAlpha(palette.accent,38)),Ui.roundRect(this,palette.surface,18,1,palette.line),null));LinearLayout copy=Ui.vertical(this);TextView title=Ui.text(this,name,13,palette.text);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);copy.addView(title);TextView count=Ui.text(this,getString(R.string.home_tool_count,ToolRegistry.inCategory(name).size()),10,palette.accent);count.setTypeface(Typeface.DEFAULT,Typeface.BOLD);count.setLetterSpacing(0.06f);copy.addView(count,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,4,0,0));card.addView(copy,new LinearLayout.LayoutParams(0,Ui.WRAP,1));TextView arrow=Ui.text(this,"›",24,palette.muted);arrow.setGravity(Gravity.CENTER);card.addView(arrow,new LinearLayout.LayoutParams(Ui.dp(this,26),Ui.dp(this,36)));card.setClickable(true);card.setFocusable(true);card.setOnClickListener(v->{Intent intent=new Intent(this,ToolListActivity.class);intent.putExtra("category",name);startReusable(intent);});card.setLayoutParams(Ui.margins(this,Ui.MATCH,Ui.WRAP,4,4,4,4));return card;
    }

    private boolean isLightTheme(){return Color.red(palette.bg)>180;}

    private int blend(int base,int tint,float amount){float safe=Math.max(0f,Math.min(1f,amount));return Color.rgb(Math.round(Color.red(base)*(1f-safe)+Color.red(tint)*safe),Math.round(Color.green(base)*(1f-safe)+Color.green(tint)*safe),Math.round(Color.blue(base)*(1f-safe)+Color.blue(tint)*safe));}

    private void showSearch(String query) {
        boolean active=!query.trim().isEmpty(); normalContent.setVisibility(active?View.GONE:View.VISIBLE); searchResults.setVisibility(active?View.VISIBLE:View.GONE); if(!active)return;
        searchResults.removeAllViews(); List<Tool> tools=ToolRegistry.search(query); if(tools.isEmpty()) searchResults.addView(Ui.text(this,"No matching calculator found. Try a different search term.",14,palette.muted),Ui.margins(this,Ui.MATCH,Ui.WRAP,4,18,4,4)); else for(Tool tool:tools) searchResults.addView(toolRow(tool));
    }

    private void renderRecentOnly() {
        if(normalContent==null)return; View tagged=normalContent.findViewWithTag("recent"); if(!(tagged instanceof LinearLayout))return; LinearLayout holder=(LinearLayout)tagged;
        if(recentTask!=null)recentTask.cancel();final int request=++recentRequest;
        renderRecent(holder,null,null);
        try {
            recentTask=CalcDb.get(this).listAsync("all","",false,3,(entries,failure)->{
                if(isDestroyed()||request!=recentRequest||normalContent==null||holder!=normalContent.findViewWithTag("recent"))return;
                renderRecent(holder,entries,failure);
            });
        } catch (RuntimeException | LinkageError failure) {
            renderRecent(holder,null,failure);
        }
    }

    private void renderRecent(LinearLayout holder,List<HistoryEntry> entries,Throwable failure){
        holder.removeAllViews();TextView title=Ui.heading(this,"Recent calculations");title.setPadding(0,Ui.dp(this,22),0,Ui.dp(this,8));holder.addView(title);
        if(failure!=null){LinearLayout errorCard=Ui.card(this);errorCard.addView(Ui.text(this,"Recent history could not be loaded.",14,palette.danger));holder.addView(errorCard);return;}
        if(entries==null){LinearLayout loading=Ui.card(this);loading.addView(Ui.text(this,"Loading recent calculations…",14,palette.muted));holder.addView(loading);return;}
        if(entries.isEmpty()){LinearLayout empty=Ui.card(this);empty.addView(Ui.text(this,"Your latest calculations will appear here.",14,palette.muted));holder.addView(empty);return;}
        for(HistoryEntry e:entries){LinearLayout row=Ui.card(this);TextView tool=Ui.text(this,e.title,14,palette.text);tool.setTypeface(Typeface.DEFAULT,Typeface.BOLD);row.addView(tool);TextView value=Ui.text(this,e.result,18,palette.accent);value.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);row.addView(value);row.addView(Ui.text(this,DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,I18n.locale(this)).format(new Date(e.createdAt)),11,palette.muted));row.setOnClickListener(v->{Intent i=new Intent(this,HistoryActivity.class);startReusable(i);});holder.addView(row,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,0,0,8));}
    }

    @Override protected void onDestroy(){if(recentTask!=null)recentTask.cancel();recentRequest++;super.onDestroy();}
}
