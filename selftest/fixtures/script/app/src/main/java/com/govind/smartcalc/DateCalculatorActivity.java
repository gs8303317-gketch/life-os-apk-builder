package com.govind.smartcalc;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.govind.smartcalc.math.DateMath;
import com.govind.smartcalc.math.DateText;
import com.govind.smartcalc.math.Numbers;
import com.govind.smartcalc.ui.Ui;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;

public final class DateCalculatorActivity extends BaseActivity {
    private final String[] modes={"Exact age & next birthday","Difference between dates","Add or subtract days"};
    private Spinner mode,operation;
    private LinearLayout inputs;
    private Button firstDate,secondDate,calculate;
    private EditText days;
    private TextView result,detail;
    private LocalDate first=LocalDate.now().minusYears(18),second=LocalDate.now();
    private boolean restoring;
    private String restoreDays="",restoreResult="—",restoreDetail="Choose dates and calculate";
    private int restoreOperation;

    @Override protected void onCreate(Bundle state){super.onCreate(state);scrollPage("Date & Age","Calendar-accurate • leap-year safe",true,false);build();if(state!=null)restoreState(state);}
    private void build(){LinearLayout selector=Ui.card(this);mode=Ui.spinner(this);mode.setAdapter(Ui.adapter(this,modes));mode.setSelection(requestedMode(getIntent()));field(selector,"Calculation type",mode);page.addView(selector);inputs=Ui.vertical(this);page.addView(inputs,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,12,0,0));LinearLayout answer=Ui.card(this);answer.addView(Ui.label(this,"RESULT"));result=Ui.text(this,"—",29,palette.accent);result.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);answer.addView(result);detail=Ui.text(this,"Choose dates and calculate",14,palette.muted);detail.setLineSpacing(0,1.25f);detail.setPadding(0,Ui.dp(this,8),0,0);answer.addView(detail);answer.setOnClickListener(v->copy("Date calculation",result.getText()+"\n"+detail.getText()));page.addView(answer);mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){rebuild(pos);}public void onNothingSelected(AdapterView<?>p){}});rebuild(mode.getSelectedItemPosition());}
    private void rebuild(int selected){inputs.removeAllViews();days=null;operation=null;LinearLayout card=Ui.card(this);if(selected==0){firstDate=dateButton(first,true);field(card,"Date of birth",firstDate);secondDate=dateButton(second,false);field(card,"Age on date",secondDate);}else if(selected==1){firstDate=dateButton(first,true);field(card,"First date",firstDate);secondDate=dateButton(second,false);field(card,"Second date",secondDate);}else{firstDate=dateButton(first,true);field(card,"Starting date",firstDate);days=Ui.edit(this,"Number of days",true);field(card,"Days",days);operation=Ui.spinner(this);operation.setAdapter(Ui.adapter(this,new String[]{"Add days","Subtract days"}));field(card,"Operation",operation);}
        LinearLayout actions=Ui.horizontal(this);Button clear=Ui.danger(this,getString(R.string.clear_all));clear.setOnClickListener(v->resetCurrentForm());actions.addView(clear,new LinearLayout.LayoutParams(0,Ui.dp(this,52),.8f));calculate=Ui.primary(this,"Calculate");calculate.setOnClickListener(v->calculate());LinearLayout.LayoutParams calculateParams=new LinearLayout.LayoutParams(0,Ui.dp(this,52),1.4f);calculateParams.setMargins(Ui.dp(this,8),0,0,0);actions.addView(calculate,calculateParams);card.addView(actions,Ui.margins(this,Ui.MATCH,Ui.dp(this,52),0,16,0,0));
        inputs.addView(card);if(restoring){if(days!=null)days.setText(restoreDays);if(operation!=null)operation.setSelection(restoreOperation);result.setText(restoreResult);detail.setText(restoreDetail);}else{result.setText("—");detail.setText("Choose dates and calculate");}}
    private Button dateButton(LocalDate value,boolean isFirst){Button button=Ui.secondary(this,DateText.format(value));button.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);button.setOnClickListener(v->{LocalDate current=isFirst?first:second;new DatePickerDialog(this,(picker,y,m,d)->{LocalDate selected=LocalDate.of(y,m+1,d);if(isFirst)first=selected;else second=selected;button.setText(DateText.format(selected));},current.getYear(),current.getMonthValue()-1,current.getDayOfMonth()).show();});return button;}
    private void calculate(){try{int selected=mode.getSelectedItemPosition();String title=modes[selected],savedTool=selected==0?"age":"date",full,resultText;if(selected==0){Period age=DateMath.age(first,second);long totalDays=ChronoUnit.DAYS.between(first,second);LocalDate next=DateMath.nextBirthday(first,second);long until=ChronoUnit.DAYS.between(second,next);resultText=age.getYears()+" years, "+age.getMonths()+" months, "+age.getDays()+" days";full="Born: "+DateText.format(first)+"\nOn: "+DateText.format(second)+"\nTotal age: "+totalDays+" days\nNext birthday: "+DateText.format(next)+" (in "+until+" days)";}else if(selected==1){long calendar=DateMath.daysBetween(first,second),working=DateMath.workingDays(first,second);resultText=calendar+" days";full="From: "+DateText.format(first)+"\nTo: "+DateText.format(second)+"\n"+(calendar/7)+" weeks + "+(calendar%7)+" days\nWorking days (Mon–Fri, end date excluded): "+working;}else{double entered=Numbers.parse(days.getText().toString(),"Days");if(entered!=Math.floor(entered))throw new IllegalArgumentException("Days must be a whole number");long amount=(long)entered;if(amount<0)throw new IllegalArgumentException("Days cannot be negative");boolean add=operation.getSelectedItemPosition()==0;LocalDate out=add?first.plusDays(amount):first.minusDays(amount);resultText=DateText.format(out);full=DateText.format(first)+(add?" + ":" − ")+amount+" days";}result.setText(resultText);detail.setText(full);save(savedTool,title,full,resultText);}catch(Exception e){error(e);}}

    private void resetCurrentForm(){first=LocalDate.now().minusYears(18);second=LocalDate.now();restoreDays="";restoreOperation=0;restoreResult="—";restoreDetail="Choose dates and calculate";restoring=false;rebuild(mode.getSelectedItemPosition());message("Date inputs cleared");}

    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("mode",mode.getSelectedItemPosition());out.putString("first",first.toString());out.putString("second",second.toString());if(days!=null)out.putString("days",days.getText().toString());if(operation!=null)out.putInt("operation",operation.getSelectedItemPosition());out.putString("result",result.getText().toString());out.putString("detail",detail.getText().toString());}
    private void restoreState(Bundle state){restoring=true;try{first=LocalDate.parse(state.getString("first",first.toString()));second=LocalDate.parse(state.getString("second",second.toString()));}catch(Exception ignored){}restoreDays=state.getString("days","");restoreOperation=state.getInt("operation",0);restoreResult=state.getString("result","—");restoreDetail=state.getString("detail","Choose dates and calculate");int selected=Math.max(0,Math.min(modes.length-1,state.getInt("mode",mode.getSelectedItemPosition())));mode.setSelection(selected);rebuild(selected);mode.post(()->restoring=false);}

    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);int requested=requestedMode(intent);if(mode!=null&&mode.getSelectedItemPosition()!=requested){restoring=false;mode.setSelection(requested);rebuild(requested);}}
    private int requestedMode(Intent intent){return intent!=null&&"date".equals(intent.getStringExtra("tool"))?1:0;}
}
