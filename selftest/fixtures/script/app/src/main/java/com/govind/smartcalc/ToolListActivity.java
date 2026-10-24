package com.govind.smartcalc;

import android.content.Intent;
import android.os.Bundle;

import com.govind.smartcalc.model.Tool;
import com.govind.smartcalc.model.ToolRegistry;
import com.govind.smartcalc.ui.Ui;

public final class ToolListActivity extends BaseActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String category=getIntent().getStringExtra("category"); if(category==null)category="Calculators";
        scrollPage(category,"Choose one calculator",true,false);
        for(Tool tool:ToolRegistry.inCategory(category))page.addView(toolRow(tool));
        if(page.getChildCount()==0)page.addView(Ui.text(this,"No calculators in this category.",14,palette.muted));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        recreate();
    }
}
