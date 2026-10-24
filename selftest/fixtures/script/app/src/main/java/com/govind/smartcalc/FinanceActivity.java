package com.govind.smartcalc;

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

import com.govind.smartcalc.math.FinanceMath;
import com.govind.smartcalc.math.Numbers;
import com.govind.smartcalc.ui.Ui;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class FinanceActivity extends BaseActivity {
    private final String[] modes = {"Discount & GST", "Profit / Loss", "Loan EMI", "Simple Interest", "Compound Interest", "Bill Split & Tip"};
    private final String[] ids = {"discount", "profit", "emi", "interest", "compound", "split"};
    private Spinner mode;
    private LinearLayout form;
    private final EditText[] fields = new EditText[4];
    private final TextView[] labels = new TextView[4];
    private TextView result, breakdown;
    private boolean restoring;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); scrollPage("Finance", "Exact currency values • transparent step-by-step results", true, false); build(); if (state != null) restoreState(state);
    }

    private void build() {
        LinearLayout selector = Ui.card(this); mode = Ui.spinner(this); mode.setAdapter(Ui.adapter(this, modes));
        mode.setSelection(requestedMode(getIntent()));
        field(selector, "Calculator", mode); page.addView(selector);
        form = Ui.card(this);
        for (int i = 0; i < 4; i++) { labels[i] = Ui.label(this, ""); form.addView(labels[i], Ui.margins(this, Ui.MATCH, Ui.WRAP, 2, 10, 2, 6)); fields[i] = Ui.edit(this, "Enter value", true); form.addView(fields[i]); }
        LinearLayout actions = Ui.horizontal(this); Button clear = Ui.danger(this, getString(R.string.clear_all)); clear.setOnClickListener(v -> clearInputs()); actions.addView(clear, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), .8f));
        Button calculate = Ui.primary(this, "Calculate"); calculate.setOnClickListener(v -> calculate()); LinearLayout.LayoutParams calculateParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1.4f); calculateParams.setMargins(Ui.dp(this, 8), 0, 0, 0); actions.addView(calculate, calculateParams); form.addView(actions, Ui.margins(this, Ui.MATCH, Ui.dp(this, 52), 0, 16, 0, 0)); page.addView(form, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        LinearLayout answer = Ui.card(this); answer.addView(Ui.label(this, "RESULT")); result = Ui.text(this, "—", 30, palette.accent); result.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); answer.addView(result);
        breakdown = Ui.text(this, "Enter values to see the complete breakdown.", 14, palette.muted); breakdown.setLineSpacing(0, 1.25f); breakdown.setPadding(0, Ui.dp(this, 9), 0, 0); answer.addView(breakdown); answer.setOnClickListener(v -> copy("Finance calculation", result.getText() + "\n" + breakdown.getText())); page.addView(answer);
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { configure(position); } public void onNothingSelected(AdapterView<?> parent) {} }); configure(mode.getSelectedItemPosition());
    }

    private void configure(int selected) {
        String[][] names = {{"ORIGINAL PRICE (₹)", "DISCOUNT (%)", "GST AFTER DISCOUNT (%)"}, {"COST PRICE (₹)", "SELLING PRICE (₹)"}, {"LOAN PRINCIPAL (₹)", "ANNUAL INTEREST (%)", "TENURE (MONTHS)"}, {"PRINCIPAL (₹)", "ANNUAL RATE (%)", "TIME (YEARS)"}, {"PRINCIPAL (₹)", "ANNUAL RATE (%)", "TIME (YEARS)", "COMPOUNDS PER YEAR"}, {"BILL AMOUNT (₹)", "TIP (%)", "NUMBER OF PEOPLE"}};
        for (int i = 0; i < 4; i++) { boolean show = i < names[selected].length; labels[i].setVisibility(show ? View.VISIBLE : View.GONE); fields[i].setVisibility(show ? View.VISIBLE : View.GONE); if (show) labels[i].setText(names[selected][i]); }
        if (!restoring) { result.setText("—"); breakdown.setText("Enter values to see the complete breakdown."); }
    }

    private void clearInputs() { for (EditText field : fields) { field.setText(""); field.setError(null); } result.setText("—"); breakdown.setText(getString(R.string.finance_empty_detail)); for (EditText field : fields) if (field.getVisibility() == View.VISIBLE) { field.requestFocus(); break; } }

    private BigDecimal nonnegative(int index, String name) { return Numbers.requireNonNegativeDecimal(fields[index].getText().toString(), name); }
    private BigDecimal positive(int index, String name) { return Numbers.requirePositiveDecimal(fields[index].getText().toString(), name); }
    private int wholePositive(int index, String name) { try { int value = positive(index, name).intValueExact(); if (value > 100000) throw new ArithmeticException(); return value; } catch (ArithmeticException error) { throw new IllegalArgumentException(name + " must be a reasonable whole number"); } }
    private BigDecimal currency(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    private BigDecimal divide(BigDecimal first, BigDecimal second) { return first.divide(second, 12, RoundingMode.HALF_UP); }

    private void calculate() {
        try {
            int selected = mode.getSelectedItemPosition(); String shown, detail;
            if (selected == 0) {
                BigDecimal original = currency(nonnegative(0, "Original price")), discount = nonnegative(1, "Discount"), gst = nonnegative(2, "GST");
                BigDecimal saved = currency(FinanceMath.percentOf(discount, original)), after = original.subtract(saved), tax = currency(FinanceMath.percentOf(gst, after)), finalPrice = currency(after.add(tax)), net = original.subtract(finalPrice);
                shown = "₹" + money(finalPrice); detail = "Original: ₹" + money(original) + "\nDiscount: " + fmt(discount) + "% = −₹" + money(saved) + "\nAfter discount: ₹" + money(after) + "\nGST: " + fmt(gst) + "% = +₹" + money(tax) + "\n" + (net.signum() >= 0 ? "Net saving: ₹" + money(net) : "Net extra after tax: ₹" + money(net.abs()));
            } else if (selected == 1) {
                BigDecimal cost = currency(positive(0, "Cost price")), sell = currency(nonnegative(1, "Selling price")), difference = sell.subtract(cost), percent = divide(difference.abs().multiply(new BigDecimal("100")), cost), margin = sell.signum() == 0 ? null : divide(difference.multiply(new BigDecimal("100")), sell);
                shown = (difference.signum() >= 0 ? "Profit ₹" : "Loss ₹") + money(difference.abs()); detail = "Cost: ₹" + money(cost) + "\nSelling: ₹" + money(sell) + "\n" + (difference.signum() >= 0 ? "Profit" : "Loss") + ": " + fmt(percent) + "%\nMargin on selling price: " + (margin == null ? "—" : fmt(margin) + "%");
            } else if (selected == 2) {
                BigDecimal principal = currency(positive(0, "Principal")), annual = nonnegative(1, "Interest rate"); int months = wholePositive(2, "Tenure");
                BigDecimal emi = currency(FinanceMath.emi(principal, annual, months)), total = currency(emi.multiply(BigDecimal.valueOf(months))), interest = total.subtract(principal);
                shown = "₹" + money(emi) + " / month"; detail = "Principal: ₹" + money(principal) + "\nRate: " + fmt(annual) + "% p.a.\nTenure: " + months + " months\nTotal interest: ₹" + money(interest) + "\nTotal payment: ₹" + money(total);
            } else if (selected == 3) {
                BigDecimal principal = currency(nonnegative(0, "Principal")), rate = nonnegative(1, "Rate"), years = nonnegative(2, "Time"), interest = currency(FinanceMath.simpleInterest(principal, rate, years)), amount = principal.add(interest);
                shown = "₹" + money(interest) + " interest"; detail = "P × R × T ÷ 100\n₹" + money(principal) + " × " + fmt(rate) + " × " + fmt(years) + " ÷ 100\nMaturity amount: ₹" + money(amount);
            } else if (selected == 4) {
                BigDecimal principal = currency(nonnegative(0, "Principal")), rate = nonnegative(1, "Rate"), years = nonnegative(2, "Time"); int frequency = wholePositive(3, "Compounds per year"); BigDecimal amount = currency(FinanceMath.compoundAmount(principal, rate, years, frequency)), interest = amount.subtract(principal);
                shown = "₹" + money(amount); detail = "Principal: ₹" + money(principal) + "\nRate: " + fmt(rate) + "% p.a.\nTime: " + fmt(years) + " years\nCompounded: " + frequency + "× per year\nInterest earned: ₹" + money(interest);
            } else {
                BigDecimal bill = currency(nonnegative(0, "Bill")), tipPercent = nonnegative(1, "Tip"); int people = wholePositive(2, "People"); BigDecimal tip = currency(FinanceMath.percentOf(tipPercent, bill)), total = bill.add(tip), each = currency(divide(total, BigDecimal.valueOf(people)));
                shown = "₹" + money(each) + " each"; detail = "Bill: ₹" + money(bill) + "\nTip: " + fmt(tipPercent) + "% = ₹" + money(tip) + "\nTotal: ₹" + money(total) + "\nSplit among " + people + " people";
            }
            result.setText(shown); breakdown.setText(detail); save(ids[selected], modes[selected], detail, shown);
        } catch (Exception error) { error(error); }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState); outState.putInt("mode", mode.getSelectedItemPosition()); for (int i = 0; i < fields.length; i++) outState.putString("field_" + i, fields[i].getText().toString()); outState.putString("result", result.getText().toString()); outState.putString("breakdown", breakdown.getText().toString());
    }

    private void restoreState(Bundle state) {
        restoring = true; int selected = Math.max(0, Math.min(modes.length - 1, state.getInt("mode", mode.getSelectedItemPosition()))); mode.setSelection(selected); configure(selected); for (int i = 0; i < fields.length; i++) fields[i].setText(state.getString("field_" + i, "")); result.setText(state.getString("result", "—")); breakdown.setText(state.getString("breakdown", "Enter values to see the complete breakdown.")); mode.post(() -> restoring = false);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int requested=requestedMode(intent);
        if(mode!=null&&mode.getSelectedItemPosition()!=requested){
            restoring=false;
            for(EditText field:fields)if(field!=null)field.setText("");
            mode.setSelection(requested);
            configure(requested);
        }
    }

    private int requestedMode(Intent intent) {
        String requested=intent==null?null:intent.getStringExtra("tool");
        for(int i=0;i<ids.length;i++)if(ids[i].equals(requested))return i;
        return 0;
    }
}
