package com.govind.smartcalc;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.govind.smartcalc.math.Numbers;
import com.govind.smartcalc.math.StatisticsMath;
import com.govind.smartcalc.ui.Ui;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class UtilityActivity extends BaseActivity {
    private final String[] modes={"Average & Sum","Ratio","Fuel Mileage","BMI"};
    private final String[] ids={"average","ratio","fuel","bmi"};
    private Spinner mode;
    private LinearLayout form;
    private final EditText[] fields=new EditText[4];
    private final TextView[] labels=new TextView[4];
    private TextView result,detail;
    private boolean restoring;
    private int configuredMode=-1;

    @Override protected void onCreate(Bundle state){super.onCreate(state);scrollPage("Everyday Utilities","Clean calculators for common tasks",true,false);build();if(state!=null)restoreState(state);else restoreDraft(requestedMode(getIntent()));}
    private void build(){
        LinearLayout chooser=Ui.card(this);mode=Ui.spinner(this);mode.setAdapter(Ui.adapter(this,modes));mode.setSelection(requestedMode(getIntent()));field(chooser,"Calculator",mode);page.addView(chooser);
        form=Ui.card(this);for(int i=0;i<4;i++){labels[i]=Ui.label(this,"");form.addView(labels[i],Ui.margins(this,Ui.MATCH,Ui.WRAP,2,10,2,6));fields[i]=Ui.edit(this,"Enter value",i!=0);form.addView(fields[i]);}
        LinearLayout actions=Ui.horizontal(this);Button clear=Ui.danger(this,getString(R.string.clear_all));clear.setOnClickListener(v->clearInputs());actions.addView(clear,new LinearLayout.LayoutParams(0,Ui.dp(this,50),.8f));Button calculate=Ui.primary(this,"Calculate");calculate.setOnClickListener(v->calculate());LinearLayout.LayoutParams calculateParams=new LinearLayout.LayoutParams(0,Ui.dp(this,50),1.4f);calculateParams.setMargins(Ui.dp(this,8),0,0,0);actions.addView(calculate,calculateParams);form.addView(actions,Ui.margins(this,Ui.MATCH,Ui.dp(this,50),0,16,0,0));page.addView(form,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,12,0,0));
        LinearLayout answer=Ui.card(this);answer.addView(Ui.label(this,"RESULT"));result=Ui.text(this,"—",29,palette.accent);result.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);answer.addView(result);detail=Ui.text(this,"Enter values to see the full calculation.",14,palette.muted);detail.setLineSpacing(0,1.25f);detail.setPadding(0,Ui.dp(this,8),0,0);answer.addView(detail);answer.setOnClickListener(v->copy("Utility result",result.getText()+"\n"+detail.getText()));page.addView(answer);mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){configure(pos);}public void onNothingSelected(AdapterView<?>p){}});configure(mode.getSelectedItemPosition());
    }
    private void configure(int m){if(!restoring&&configuredMode>=0&&configuredMode!=m)for(EditText input:fields)if(input!=null)input.setText("");configuredMode=m;String[][] names={{"VALUES (COMMA OR SPACE SEPARATED)"},{"FIRST TERM (A)","SECOND TERM (B)","OPTIONAL: SCALE A TO"},{"DISTANCE (KM)","FUEL USED (LITRES)","OPTIONAL FUEL PRICE (₹/LITRE)"},{"WEIGHT (KG)","HEIGHT (CM)"}};for(int i=0;i<4;i++){boolean show=i<names[m].length;labels[i].setVisibility(show?View.VISIBLE:View.GONE);fields[i].setVisibility(show?View.VISIBLE:View.GONE);boolean listInput=m==0&&i==0;fields[i].setInputType(listInput?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS:InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);fields[i].setFilters(new InputFilter[]{new InputFilter.LengthFilter(listInput?StatisticsMath.MAX_INPUT_CHARS:128)});if(show){labels[i].setText(names[m][i]);fields[i].setHint(m==0?"e.g. 12, 18, 24":"Enter value");}}if(!restoring){result.setText("—");detail.setText("Enter values to see the full calculation.");}}
    private void calculate(){try{int m=mode.getSelectedItemPosition();String shown,steps;if(m==0){String raw=fields[0].getText().toString().trim();StatisticsMath.Summary summary=StatisticsMath.summarize(raw);shown=fmt(summary.average);steps="Values: "+raw+"\nCount: "+summary.count+"\nSum: "+fmt(summary.sum)+"\nMinimum: "+fmt(summary.minimum)+"\nMaximum: "+fmt(summary.maximum);}else if(m==1){double a=Numbers.requirePositive(fields[0].getText().toString(),"First term"),b=Numbers.requirePositive(fields[1].getText().toString(),"Second term");long ai=Math.round(a),bi=Math.round(b);if(Math.abs(a-ai)<1e-9&&Math.abs(b-bi)<1e-9){long gcd=gcd(ai,bi);shown=(ai/gcd)+" : "+(bi/gcd);}else{shown=fmt(a/b)+" : 1";}steps=fmt(a)+" : "+fmt(b);String scale=fields[2].getText().toString().trim();if(!scale.isEmpty()){double target=Numbers.requirePositive(scale,"Scale value");steps+="\nIf A = "+fmt(target)+", B = "+fmt(target*b/a);} }else if(m==2){double distance=Numbers.requireNonNegative(fields[0].getText().toString(),"Distance"),fuel=Numbers.requirePositive(fields[1].getText().toString(),"Fuel used"),mileage=distance/fuel;shown=fmt(mileage)+" km/l";steps=fmt(distance)+" km ÷ "+fmt(fuel)+" litre\nFuel per 100 km: "+fmt(distance==0?0:fuel*100d/distance)+" L";String price=fields[2].getText().toString().trim();if(!price.isEmpty()){BigDecimal perLitre=Numbers.requireNonNegativeDecimal(price,"Fuel price"),used=Numbers.parseDecimal(fields[1].getText().toString(),"Fuel used"),cost=used.multiply(perLitre).setScale(2,RoundingMode.HALF_UP);steps+="\nTrip fuel cost: ₹"+money(cost)+"\nCost per km: "+(distance==0?"—":"₹"+money(cost.divide(BigDecimal.valueOf(distance),2,RoundingMode.HALF_UP)));}}else{double weight=Numbers.requirePositive(fields[0].getText().toString(),"Weight"),cm=Numbers.requirePositive(fields[1].getText().toString(),"Height"),metres=cm/100d,bmi=weight/(metres*metres);String category=bmi<18.5?"Underweight":bmi<25?"Healthy range":bmi<30?"Overweight":"Obesity range";shown=fmt(bmi)+" BMI";steps=fmt(weight)+" kg ÷ ("+fmt(metres)+" m)²\nCategory: "+category+"\nBMI is a screening measure, not a diagnosis.";}result.setText(shown);detail.setText(steps);save(ids[m],modes[m],steps,shown);persistDraft();}catch(Exception e){error(e);}}
    private long gcd(long a,long b){a=Math.abs(a);b=Math.abs(b);while(b!=0){long t=a%b;a=b;b=t;}return a==0?1:a;}
    private void clearInputs(){for(EditText input:fields){input.setText("");input.setError(null);}result.setText("—");detail.setText(getString(R.string.utility_empty_detail));persistDraft();for(EditText input:fields)if(input.getVisibility()==View.VISIBLE){input.requestFocus();break;}}
    @Override protected void onPause(){persistDraft();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){persistDraft();super.onSaveInstanceState(out);out.putInt("mode",mode.getSelectedItemPosition());}
    private void restoreState(Bundle state){int selected=Math.max(0,Math.min(modes.length-1,state.getInt("mode",requestedMode(getIntent()))));restoreDraft(selected);}
    private void persistDraft(){if(mode==null)return;SharedPreferences.Editor editor=getSharedPreferences("utility_draft",0).edit().putInt("mode",mode.getSelectedItemPosition()).putString("result",result.getText().toString()).putString("detail",detail.getText().toString());for(int i=0;i<fields.length;i++)editor.putString("field_"+i,fields[i].getText().toString());editor.apply();}
    private void restoreDraft(int selected){restoring=true;mode.setSelection(selected);configure(selected);SharedPreferences draft=getSharedPreferences("utility_draft",0);if(draft.getInt("mode",-1)==selected){for(int i=0;i<fields.length;i++)fields[i].setText(draft.getString("field_"+i,""));result.setText(draft.getString("result","—"));detail.setText(draft.getString("detail","Enter values to see the full calculation."));}mode.post(()->restoring=false);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);int requested=requestedMode(intent);if(mode!=null&&mode.getSelectedItemPosition()!=requested){restoring=false;for(EditText field:fields)if(field!=null)field.setText("");mode.setSelection(requested);configure(requested);persistDraft();}}
    private int requestedMode(Intent intent){String requested=intent==null?null:intent.getStringExtra("tool");for(int i=0;i<ids.length;i++)if(ids[i].equals(requested))return i;return 0;}
}
