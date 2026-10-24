package com.govind.smartcalc;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.govind.smartcalc.math.ExpressionEngine;
import com.govind.smartcalc.ui.Ui;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

public final class CalculatorActivity extends BaseActivity {
    private static final int TAPE_LIMIT=100;
    private final ExpressionEngine engine=new ExpressionEngine();
    private final ArrayList<String> tape=new ArrayList<String>();
    private EditText expression;
    private TextView result;
    private LinearLayout scientific;
    private Button tapeButton, modeButton;
    private double answer=0;

    @Override protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);scrollPage("Calculator","Standard + scientific • DEG mode",true,false);build();restoreDraft();if(savedInstanceState!=null)restoreState(savedInstanceState);
    }

    private void build(){
        LinearLayout display=Ui.card(this);TextView label=Ui.label(this,"EXPRESSION");display.addView(label);expression=Ui.edit(this,"0",false);expression.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);expression.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});expression.setTextSize(25);expression.setGravity(Gravity.END);expression.setTypeface(Typeface.MONOSPACE);display.addView(expression,Ui.margins(this,Ui.MATCH,Ui.dp(this,64),0,7,0,0));result=Ui.text(this,"0",34,palette.accent);result.setGravity(Gravity.END);result.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);result.setPadding(0,Ui.dp(this,8),0,Ui.dp(this,6));result.setOnClickListener(v->copy("Result",result.getText().toString()));display.addView(result);page.addView(display);
        LinearLayout tools=Ui.horizontal(this);
        modeButton=Ui.secondary(this,"Scientific");modeButton.setTextSize(12);modeButton.setOnClickListener(v->{scientific.setVisibility(scientific.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);modeButton.setText(scientific.getVisibility()==View.VISIBLE?"Standard":"Scientific");});tools.addView(modeButton,new LinearLayout.LayoutParams(0,Ui.dp(this,48),1));
        tapeButton=Ui.secondary(this,"Tape (0)");tapeButton.setTextSize(12);tapeButton.setOnClickListener(v->showTape());LinearLayout.LayoutParams tapeParams=new LinearLayout.LayoutParams(0,Ui.dp(this,48),1);tapeParams.setMargins(Ui.dp(this,8),0,Ui.dp(this,8),0);tools.addView(tapeButton,tapeParams);
        Button reset=Ui.danger(this,getString(R.string.clear_all));reset.setTextSize(12);reset.setOnClickListener(v->resetCalculator());tools.addView(reset,new LinearLayout.LayoutParams(0,Ui.dp(this,48),1));
        page.addView(tools,Ui.margins(this,Ui.MATCH,Ui.dp(this,48),0,12,0,0));
        scientific=Ui.vertical(this);scientific.setVisibility(View.GONE);scientific.setBackground(Ui.roundRect(this,palette.surface,20,1,palette.line));scientific.setPadding(Ui.dp(this,9),Ui.dp(this,9),Ui.dp(this,9),Ui.dp(this,9));scientific.addView(keyRow(new String[]{"sin(","cos(","tan(","sqrt("},false));scientific.addView(keyRow(new String[]{"log(","ln(","π","e"},false));scientific.addView(keyRow(new String[]{"^","!","abs(","ANS"},false));page.addView(scientific,Ui.margins(this,Ui.MATCH,Ui.WRAP,0,0,0,10));
        LinearLayout keypad=Ui.vertical(this);keypad.setBackground(Ui.roundRect(this,palette.surface,24,1,palette.line));keypad.setPadding(Ui.dp(this,10),Ui.dp(this,10),Ui.dp(this,10),Ui.dp(this,10));keypad.addView(keyRow(new String[]{"C","⌫","(",")"},false));keypad.addView(keyRow(new String[]{"7","8","9","÷"},false));keypad.addView(keyRow(new String[]{"4","5","6","×"},false));keypad.addView(keyRow(new String[]{"1","2","3","−"},false));keypad.addView(keyRow(new String[]{"±","0",".","+"},false));keypad.addView(keyRow(new String[]{"%","ANS","=","="},true));page.addView(keypad);
        TextView hint=Ui.text(this,"Functions use degrees. Tap the result to copy. Every '=' is saved with its full expression.",12,palette.muted);hint.setPadding(Ui.dp(this,4),Ui.dp(this,12),Ui.dp(this,4),0);page.addView(hint);
    }

    private LinearLayout keyRow(String[] keys,boolean last){LinearLayout row=Ui.horizontal(this);for(int i=0;i<keys.length;i++){String key=keys[i];if(last&&i==3)continue;Button button=keyButton(key);button.setOnClickListener(v->press(key));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,Ui.dp(this,58),"=".equals(key)&&last?2:1);lp.setMargins(Ui.dp(this,4),Ui.dp(this,4),Ui.dp(this,4),Ui.dp(this,4));row.addView(button,lp);}return row;}

    private Button keyButton(String key){
        boolean light=Color.red(palette.bg)>180;
        boolean equals="=".equals(key),destructive="C".equals(key)||"⌫".equals(key),operator=isOperator(key),number=isNumberKey(key);
        int blue=light?Color.rgb(31,94,221):Color.rgb(105,184,255);
        int indigo=light?Color.rgb(42,80,196):Color.rgb(75,105,232);
        int fill,textColor,stroke;
        if(equals){fill=indigo;textColor=Color.WHITE;stroke=Ui.withAlpha(Color.WHITE,36);}
        else if(destructive){fill=Ui.withAlpha(palette.danger,light?22:30);textColor=palette.danger;stroke=Ui.withAlpha(palette.danger,85);}
        else if(operator){fill=Ui.withAlpha(blue,light?22:30);textColor=blue;stroke=Ui.withAlpha(blue,75);}
        else if(number){fill=light?Color.WHITE:palette.raised;textColor=palette.text;stroke=palette.line;}
        else{fill=Ui.withAlpha(palette.muted,light?16:22);textColor=palette.text;stroke=Ui.withAlpha(palette.muted,55);}
        Button button=Ui.button(this,key,fill,textColor,equals||number||operator||destructive);
        button.setTextSize(equals?24:number?20:operator?20:destructive?18:15);
        button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        button.setLetterSpacing(equals?0.03f:0.01f);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(Ui.withAlpha(textColor,48)),Ui.roundRect(this,fill,18,1,stroke),null));
        button.setElevation(equals?Ui.dp(this,3):0);
        if("C".equals(key))button.setContentDescription("Clear expression");
        else if("⌫".equals(key))button.setContentDescription("Delete last character");
        else if(equals)button.setContentDescription("Calculate result");
        return button;
    }

    private boolean isOperator(String key){return "+".equals(key)||"−".equals(key)||"×".equals(key)||"÷".equals(key)||"%".equals(key)||"±".equals(key)||"^".equals(key)||"!".equals(key);}

    private boolean isNumberKey(String key){return ".".equals(key)||(key.length()==1&&Character.isDigit(key.charAt(0)));}

    private void press(String key){
        expression.setError(null);
        if("C".equals(key)){expression.setText("");result.setText("0");return;}
        if("⌫".equals(key)){String current=expression.getText().toString();if(!current.isEmpty())expression.setText(current.substring(0,current.length()-1));expression.setSelection(expression.length());return;}
        if("=".equals(key)){evaluate();return;}
        if("ANS".equals(key)){append(fmt(answer));return;}
        if("±".equals(key)){String current=expression.getText().toString();if(current.startsWith("-(")&&current.endsWith(")"))expression.setText(current.substring(2,current.length()-1));else if(!current.isEmpty())expression.setText("-("+current+")");else expression.setText("-");expression.setSelection(expression.length());return;}
        if(")".equals(key)&&!hasUnclosedBracket()){message("Add an opening bracket first");return;}
        append(key);
    }

    private void append(String value){
        if(expression.length()+value.length()>500){message("Expression is too long");return;}
        int start=Math.max(0,expression.getSelectionStart());int end=Math.max(0,expression.getSelectionEnd());
        if(".".equals(value)&&numberAtCaretHasDecimal(start)){message("This number already has a decimal point");return;}
        expression.getText().replace(Math.min(start,end),Math.max(start,end),value);
    }

    private boolean numberAtCaretHasDecimal(int caret){
        CharSequence text=expression.getText();
        for(int i=Math.min(caret,text.length())-1;i>=0;i--){char c=text.charAt(i);if(c=='.')return true;if(!Character.isDigit(c))break;}
        return false;
    }

    private boolean hasUnclosedBracket(){
        int balance=0;String text=expression.getText().toString();
        for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c=='(')balance++;else if(c==')')balance--;}
        return balance>0;
    }

    private void evaluate(){try{String raw=expression.getText().toString();double value=engine.evaluate(raw);answer=value;String formatted=fmt(value);result.setText(formatted);String step=raw+" = "+formatted;if(tape.size()>=TAPE_LIMIT)tape.remove(0);tape.add(step);tapeButton.setText("Tape ("+tape.size()+")");save("calculator","Calculator",raw,formatted);expression.setText(formatted);expression.setSelection(expression.length());persistDraft();}catch(Exception e){expression.setError(e.getMessage()==null?"Invalid calculation":e.getMessage());result.setText("Check input");error(e);}}

    private void showTape(){if(tape.isEmpty()){message("Press = to add a calculation to this tape");return;}StringBuilder text=new StringBuilder();for(int i=0;i<tape.size();i++)text.append(i+1).append(". ").append(tape.get(i)).append('\n');new AlertDialog.Builder(this).setTitle("Current calculation tape").setMessage(text.toString()).setNeutralButton("Copy",(d,w)->copy("Calculator tape",text.toString())).setNegativeButton("Clear tape",(d,w)->{tape.clear();tapeButton.setText("Tape (0)");persistDraft();}).setPositiveButton("Done",null).show();}

    private void resetCalculator(){expression.setError(null);expression.setText("");result.setText("0");answer=0;tape.clear();tapeButton.setText(getString(R.string.calculator_tape_empty));scientific.setVisibility(View.GONE);modeButton.setText(getString(R.string.scientific));persistDraft();message("Calculator cleared");}

    @Override protected void onPause(){persistDraft();super.onPause();}

    @Override protected void onSaveInstanceState(Bundle outState){persistDraft();super.onSaveInstanceState(outState);outState.putString("expression",expression.getText().toString());outState.putString("result",result.getText().toString());outState.putDouble("answer",answer);outState.putBoolean("scientific",scientific.getVisibility()==View.VISIBLE);}

    private void persistDraft(){
        if(expression==null)return;
        StringBuilder encoded=new StringBuilder();
        int start=Math.max(0,tape.size()-TAPE_LIMIT);
        for(int i=start;i<tape.size();i++){if(encoded.length()>0)encoded.append(';');encoded.append(Base64.encodeToString(tape.get(i).getBytes(StandardCharsets.UTF_8),Base64.NO_WRAP|Base64.URL_SAFE));}
        getSharedPreferences("calculator_draft",0).edit().putString("expression",expression.getText().toString()).putString("result",result.getText().toString()).putString("answer",Double.toString(answer)).putBoolean("scientific",scientific.getVisibility()==View.VISIBLE).putString("tape",encoded.toString()).apply();
    }

    private void restoreDraft(){
        SharedPreferences draft=getSharedPreferences("calculator_draft",0);
        expression.setText(draft.getString("expression",""));result.setText(draft.getString("result","0"));
        try{answer=Double.parseDouble(draft.getString("answer","0"));}catch(NumberFormatException ignored){answer=0;}
        boolean open=draft.getBoolean("scientific",false);scientific.setVisibility(open?View.VISIBLE:View.GONE);modeButton.setText(open?"Standard":"Scientific");
        tape.clear();String stored=draft.getString("tape","");if(!stored.isEmpty())for(String part:stored.split(";")){try{String step=new String(Base64.decode(part,Base64.NO_WRAP|Base64.URL_SAFE),StandardCharsets.UTF_8);if(!step.isEmpty()){if(tape.size()>=TAPE_LIMIT)tape.remove(0);tape.add(step);}}catch(IllegalArgumentException ignored){}}
        tapeButton.setText("Tape ("+tape.size()+")");if(expression.length()>0)expression.setSelection(expression.length());
    }

    private void restoreState(Bundle state){expression.setText(state.getString("expression",expression.getText().toString()));result.setText(state.getString("result",result.getText().toString()));answer=state.getDouble("answer",answer);boolean open=state.getBoolean("scientific",scientific.getVisibility()==View.VISIBLE);scientific.setVisibility(open?View.VISIBLE:View.GONE);modeButton.setText(open?"Standard":"Scientific");tapeButton.setText("Tape ("+tape.size()+")");if(expression.length()>0)expression.setSelection(expression.length());}
}
