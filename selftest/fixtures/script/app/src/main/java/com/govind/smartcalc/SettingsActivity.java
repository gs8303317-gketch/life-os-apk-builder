package com.govind.smartcalc;

import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;

import com.govind.smartcalc.data.CalcDb;
import com.govind.smartcalc.ui.I18n;
import com.govind.smartcalc.ui.Ui;

public final class SettingsActivity extends BaseActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        scrollPage("Settings","Appearance, precision and privacy",false,true);
        section("Appearance","Changes apply instantly.");
        Spinner theme=Ui.spinner(this);String[] themes={"AMOLED","Dark","Light"};theme.setAdapter(Ui.adapter(this,themes));theme.setSelection(index(themes,getSharedPreferences("settings",0).getString("theme","AMOLED")));field(page,"Theme",theme);
        Spinner language=Ui.spinner(this);String[] languages={"Hinglish","English"};String[] languageLabels={"English (India)","English (Global)"};language.setAdapter(Ui.adapter(this,languageLabels));language.setSelection(index(languages,getSharedPreferences("settings",0).getString("language","Hinglish")));field(page,"App language",language);
        Spinner precision=Ui.spinner(this);String[] digits={"0","1","2","3","4","5","6","7","8"};precision.setAdapter(Ui.adapter(this,digits));precision.setSelection(Math.max(0,Math.min(8,getSharedPreferences("settings",0).getInt("precision",4))));field(page,"Maximum decimal places",precision);
        Button save=Ui.primary(this,"Save settings");save.setOnClickListener(v->{String selectedLanguage=languages[language.getSelectedItemPosition()];getSharedPreferences("settings",0).edit().putString("theme",themes[theme.getSelectedItemPosition()]).putString("language",selectedLanguage).putInt("precision",precision.getSelectedItemPosition()).apply();if(!I18n.applyPlatformLocale(this,selectedLanguage))recreate();});page.addView(save,Ui.margins(this,Ui.MATCH,Ui.dp(this,50),0,18,0,0));

        section("Data & privacy","Everything stays on this phone. The app has no internet permission.");
        Button clear=Ui.danger(this,"Clear all calculation history");clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear all history?").setMessage("This permanently removes every saved calculation and favorite.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->CalcDb.get(this).clearAsync((cleared,failure)->{if(isDestroyed())return;if(failure!=null)error(failure);else message("History cleared");})).show());page.addView(clear);
        section("About",null);TextView about=Ui.text(this,"Govind Smart Calculator\nVersion "+AppInfo.versionName(this)+"\nBuilt for Android 12 and newer\n\nExact money math • Async database • Binder-safe drafts • Startup recovery\nOffline • No ads • No account • No unnecessary permissions",14,palette.muted);about.setLineSpacing(0,1.25f);page.addView(about);
    }
    private int index(String[] values,String value){for(int i=0;i<values.length;i++)if(values[i].equals(value))return i;return 0;}
}
