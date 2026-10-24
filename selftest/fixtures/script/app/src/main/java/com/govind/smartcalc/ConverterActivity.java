package com.govind.smartcalc;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.govind.smartcalc.math.ConversionEngine;
import com.govind.smartcalc.math.Numbers;
import com.govind.smartcalc.ui.Ui;

public final class ConverterActivity extends BaseActivity {
    private Spinner category,from,to;
    private EditText value;
    private TextView result,detail;
    private int restoreFrom=-1,restoreTo=-1;
    private boolean restoringState;

    @Override protected void onCreate(Bundle state){super.onCreate(state);scrollPage("Unit Converter","Weight, length, area, volume, temperature and more",true,false);build();if(state!=null)restoreState(state);}
    private void build(){
        LinearLayout form=Ui.card(this);category=Ui.spinner(this);category.setAdapter(Ui.adapter(this,ConversionEngine.categories()));field(form,"Category",category);value=Ui.edit(this,"Value to convert",true);field(form,"Value",value);from=Ui.spinner(this);field(form,"From",from);to=Ui.spinner(this);field(form,"To",to);
        LinearLayout secondaryActions=Ui.horizontal(this);Button swap=Ui.secondary(this,"Swap units");swap.setOnClickListener(v->{int a=from.getSelectedItemPosition(),b=to.getSelectedItemPosition();from.setSelection(b);to.setSelection(a);});secondaryActions.addView(swap,new LinearLayout.LayoutParams(0,Ui.dp(this,46),1));
        Button clear=Ui.danger(this,getString(R.string.clear_all));clear.setOnClickListener(v->clearInput());LinearLayout.LayoutParams clearParams=new LinearLayout.LayoutParams(0,Ui.dp(this,46),1);clearParams.setMargins(Ui.dp(this,8),0,0,0);secondaryActions.addView(clear,clearParams);form.addView(secondaryActions,Ui.margins(this,Ui.MATCH,Ui.dp(this,46),0,12,0,0));
        Button convert=Ui.primary(this,"Convert");convert.setOnClickListener(v->convert());form.addView(convert,Ui.margins(this,Ui.MATCH,Ui.dp(this,50),0,8,0,0));page.addView(form);
        LinearLayout answer=Ui.card(this);answer.addView(Ui.label(this,"CONVERTED VALUE"));result=Ui.text(this,"—",30,palette.accent);result.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);answer.addView(result);detail=Ui.text(this,"Choose units and enter a value.",13,palette.muted);detail.setPadding(0,Ui.dp(this,8),0,0);answer.addView(detail);answer.setOnClickListener(v->copy("Converted value",result.getText()+"\n"+detail.getText()));page.addView(answer,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,12,0,0));category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){loadUnits();}public void onNothingSelected(AdapterView<?>p){}});loadUnits();
    }
    private void loadUnits(){String selected=(String)category.getSelectedItem();if(selected==null)return;String[] units=ConversionEngine.units(selected);from.setAdapter(Ui.adapter(this,units));to.setAdapter(Ui.adapter(this,units));if(restoringState&&restoreFrom>=0){from.setSelection(Math.min(restoreFrom,Math.max(0,units.length-1)));to.setSelection(Math.min(restoreTo,Math.max(0,units.length-1)));}else if(units.length>1)to.setSelection(1);}
    private void convert(){try{double input=Numbers.parse(value.getText().toString(),"Value");String cat=(String)category.getSelectedItem(),a=(String)from.getSelectedItem(),b=(String)to.getSelectedItem();double output=ConversionEngine.convert(cat,a,b,input);String shown=fmt(output)+" "+b;String step=fmt(input)+" "+a+" = "+shown;result.setText(shown);detail.setText(step);save("converter",cat+" conversion",step,shown);}catch(Exception e){error(e);}}
    private void clearInput(){value.setText("");value.setError(null);result.setText("—");detail.setText(getString(R.string.converter_empty_detail));value.requestFocus();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("category",category.getSelectedItemPosition());out.putInt("from",from.getSelectedItemPosition());out.putInt("to",to.getSelectedItemPosition());out.putString("value",value.getText().toString());out.putString("result",result.getText().toString());out.putString("detail",detail.getText().toString());}
    private void restoreState(Bundle state){restoringState=true;restoreFrom=state.getInt("from",0);restoreTo=state.getInt("to",1);int selected=Math.max(0,Math.min(ConversionEngine.categories().length-1,state.getInt("category",0)));category.setSelection(selected);loadUnits();value.setText(state.getString("value",""));result.setText(state.getString("result","—"));detail.setText(state.getString("detail","Choose units and enter a value."));category.post(()->restoringState=false);}
}
