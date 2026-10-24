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

import com.govind.smartcalc.math.FinanceMath;
import com.govind.smartcalc.math.Numbers;
import com.govind.smartcalc.ui.Ui;

import java.math.BigDecimal;

public final class PercentageActivity extends BaseActivity {
    private final String[] modes={"X% of a value","One value is what % of another","Percentage increase / decrease"};
    private Spinner mode;
    private EditText first,second;
    private TextView firstLabel,secondLabel,result;

    @Override protected void onCreate(Bundle state){super.onCreate(state);scrollPage("Percentage","Exact decimal percentage calculations",true,false);build();if(state!=null)restoreState(state);}
    private void build(){
        LinearLayout form=Ui.card(this);mode=Ui.spinner(this);mode.setAdapter(Ui.adapter(this,modes));field(form,"Calculation type",mode);
        firstLabel=Ui.label(this,"");form.addView(firstLabel,Ui.margins(this,Ui.MATCH,Ui.WRAP,2,12,2,6));first=Ui.edit(this,"Enter value",true);form.addView(first);
        secondLabel=Ui.label(this,"");form.addView(secondLabel,Ui.margins(this,Ui.MATCH,Ui.WRAP,2,12,2,6));second=Ui.edit(this,"Enter value",true);form.addView(second);
        LinearLayout actions=Ui.horizontal(this);Button clear=Ui.danger(this,getString(R.string.clear_all));clear.setOnClickListener(v->clearInputs());actions.addView(clear,new LinearLayout.LayoutParams(0,Ui.dp(this,50),.8f));
        Button calculate=Ui.primary(this,"Calculate percentage");calculate.setOnClickListener(v->calculate());LinearLayout.LayoutParams calculateParams=new LinearLayout.LayoutParams(0,Ui.dp(this,50),1.4f);calculateParams.setMargins(Ui.dp(this,8),0,0,0);actions.addView(calculate,calculateParams);form.addView(actions,Ui.margins(this,Ui.MATCH,Ui.dp(this,50),0,16,0,0));
        page.addView(form);LinearLayout answer=Ui.card(this);answer.addView(Ui.label(this,"RESULT"));result=Ui.text(this,"—",32,palette.accent);result.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);result.setOnClickListener(v->copy("Percentage result",result.getText().toString()));answer.addView(result);page.addView(answer,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,12,0,0));mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){labels(pos);}public void onNothingSelected(AdapterView<?>p){}});labels(mode.getSelectedItemPosition());
    }
    private void labels(int position){if(position==0){firstLabel.setText("PERCENTAGE (X)");secondLabel.setText("VALUE");}else if(position==1){firstLabel.setText("PART / FIRST VALUE");secondLabel.setText("TOTAL / SECOND VALUE");}else{firstLabel.setText("OLD VALUE");secondLabel.setText("NEW VALUE");}}
    private void calculate(){try{BigDecimal a=Numbers.parseDecimal(first.getText().toString(),"First value"),b=Numbers.parseDecimal(second.getText().toString(),"Second value");int m=mode.getSelectedItemPosition();BigDecimal value;String detail,title=modes[m];if(m==0){value=FinanceMath.percentOf(a,b);detail=fmt(a)+"% of "+fmt(b);}else if(m==1){value=FinanceMath.whatPercent(a,b);detail=fmt(a)+" is what percent of "+fmt(b);}else{value=FinanceMath.percentChange(a,b);detail="From "+fmt(a)+" to "+fmt(b);}String shown=fmt(value)+(m==0?"":"%");if(m==2)shown=(value.signum()>=0?"+":"")+shown;result.setText(shown);save("percentage",title,detail,shown);}catch(Exception e){error(e);}}
    private void clearInputs(){first.setText("");second.setText("");first.setError(null);second.setError(null);result.setText("—");first.requestFocus();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("mode",mode.getSelectedItemPosition());out.putString("first",first.getText().toString());out.putString("second",second.getText().toString());out.putString("result",result.getText().toString());}
    private void restoreState(Bundle state){int selected=Math.max(0,Math.min(modes.length-1,state.getInt("mode",0)));mode.setSelection(selected);labels(selected);first.setText(state.getString("first",""));second.setText(state.getString("second",""));result.setText(state.getString("result","—"));}
}
