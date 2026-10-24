package com.govind.smartcalc;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.util.TypedValue;

import com.govind.smartcalc.math.MarketMath;
import com.govind.smartcalc.math.MarketReceiptFormatter;
import com.govind.smartcalc.math.Numbers;
import com.govind.smartcalc.ui.Ui;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MarketActivity extends BaseActivity {
    private final ArrayList<MarketLine> lines = new ArrayList<MarketLine>();
    private EditText item, rate, quantity, budgetRate, budgetAmount;
    private Spinner rateUnit, quantityUnit, budgetRateUnit;
    private TextView totalText, countText, totalDockText, budgetResult, budgetDetail;
    private LinearLayout tape, addPanel, budgetPanel, receiptPanel;
    private Button addButton, addTab, budgetTab, receiptTab;
    private int editing = -1;
    private int pendingDeleteIndex = -1;
    private int activePanel;
    private AlertDialog deleteDialog;
    private boolean restoring;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        scrollPage("Market Price Calculator", "Exact pricing • grams, paav, kilograms, litres, and pieces", true, false);
        build();
        restoreDraft();
        renderTape();
        if(savedInstanceState!=null){activePanel=savedInstanceState.getInt("active_panel",0);showPanel(activePanel);pendingDeleteIndex=savedInstanceState.getInt("pending_delete",-1);if(pendingDeleteIndex>=0)tape.post(()->showDeleteConfirmation(pendingDeleteIndex));}
    }

    private void build() {
        LinearLayout totalCard = Ui.card(this);
        LinearLayout totalHead = Ui.horizontal(this);
        totalHead.addView(Ui.label(this, "EXACT TOTAL"), new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        Button clearAll = Ui.button(this, getString(R.string.clear_all), Ui.withAlpha(palette.danger, 22), palette.danger, true);
        clearAll.setTextSize(12); clearAll.setContentDescription("Clear current market calculation"); clearAll.setOnClickListener(v -> confirmClearSession());
        totalHead.addView(clearAll, new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 42)));
        totalCard.addView(totalHead);
        totalText = Ui.text(this, "₹0.00", 36, palette.accent);
        totalText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); totalText.setSingleLine(true); totalText.setAutoSizeTextTypeUniformWithConfiguration(22, 36, 1, TypedValue.COMPLEX_UNIT_SP);
        totalCard.addView(totalText);
        countText = Ui.text(this, "No items added", 13, palette.muted);
        totalCard.addView(countText);
        page.addView(totalCard);

        LinearLayout tabs = Ui.horizontal(this); tabs.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4)); tabs.setBackground(Ui.roundRect(this, palette.surface, 18, 1, palette.line));
        addTab = panelTab("Add item", 0); budgetTab = panelTab("Budget", 1); receiptTab = panelTab("Receipt", 2);
        tabs.addView(addTab, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
        LinearLayout.LayoutParams budgetTabParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1); budgetTabParams.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0); tabs.addView(budgetTab, budgetTabParams);
        tabs.addView(receiptTab, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
        page.addView(tabs, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));

        addPanel = Ui.vertical(this);
        addPanel.addView(panelHeading("Add item", "First enter the shop rate, then enter the quantity you want to buy."));
        item = Ui.edit(this, "e.g. Onions", false); item.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        rate = Ui.edit(this, "e.g. 40", true);
        rateUnit = Ui.spinner(this); rateUnit.setAdapter(Ui.adapter(this, MarketMath.RATE_UNITS));
        quantity = Ui.edit(this, "e.g. 250", true);
        quantityUnit = Ui.spinner(this); quantityUnit.setAdapter(Ui.adapter(this, MarketMath.QUANTITY_UNITS));
        rateUnit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!restoring && editing < 0 && quantity.getText().toString().trim().isEmpty()) quantityUnit.setSelection(position <= 3 || position == 9 ? 0 : position <= 6 ? 9 : 11);
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        LinearLayout rateCard = Ui.card(this);
        groupHeader(rateCard, "1", "Product & shop rate", "Example: Onions at ₹40 per kg.");
        field(rateCard, "Product name (optional)", item);
        pairedFields(rateCard, "Shop price (₹)", rate, 1f, "Price is for", rateUnit, 1.15f);
        Button saved = Ui.secondary(this, "Use a saved product rate"); saved.setOnClickListener(v -> showSavedRates());
        rateCard.addView(saved, Ui.margins(this, Ui.MATCH, Ui.dp(this, 48), 0, 12, 0, 0));
        addPanel.addView(rateCard);

        LinearLayout quantityCard = Ui.card(this);
        groupHeader(quantityCard, "2", "Quantity to buy", "Example: 250 g, 1 paav, or 2 kg.");
        pairedFields(quantityCard, "Buy quantity", quantity, 1f, "Buying unit", quantityUnit, 1.15f);
        TextView quickLabel = Ui.label(this, "COMMON BUY QUANTITIES");
        quickLabel.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6)); quantityCard.addView(quickLabel);
        HorizontalScrollView quickScroll = new HorizontalScrollView(this); quickScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout quick = Ui.horizontal(this); quickScroll.addView(quick);
        quick(quick, "50 g", "50", "g"); quick(quick, "100 g", "100", "g"); quick(quick, "1 paav", "1", "paav (250 g)");
        quick(quick, "2 paav", "2", "paav (250 g)"); quick(quick, "3 paav", "3", "paav (250 g)"); quick(quick, "1 kg", "1", "kg");
        quick(quick, "Sawa (1.25 kg)", "1", "sawa kg (1250 g)"); quick(quick, "Dedh (1.5 kg)", "1", "dedh kg (1500 g)"); quick(quick, "2 kg", "2", "kg"); quick(quick, "Dhai (2.5 kg)", "1", "dhai kg (2500 g)");
        quantityCard.addView(quickScroll, new LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(this, 52)));
        addPanel.addView(quantityCard, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        page.addView(addPanel);

        budgetPanel = Ui.vertical(this); budgetPanel.addView(panelHeading("Budget quantity", "Enter a rate and budget to see exactly how much you can buy."));
        budgetRate = Ui.edit(this, "e.g. 40", true); budgetRateUnit = Ui.spinner(this); budgetRateUnit.setAdapter(Ui.adapter(this, MarketMath.RATE_UNITS));
        LinearLayout budgetRateCard = Ui.card(this); groupHeader(budgetRateCard, "1", "Shop rate", "Enter the price quoted by the shopkeeper.");
        pairedFields(budgetRateCard, "Shop price (₹)", budgetRate, 1f, "Price is for", budgetRateUnit, 1.15f); budgetPanel.addView(budgetRateCard);
        LinearLayout budgetForm = Ui.card(this); groupHeader(budgetForm, "2", "Your budget", "Enter how much money you want to spend.");
        budgetAmount = Ui.edit(this, "e.g. 100", true); Button calculateBudget = Ui.primary(this, "Calculate"); calculateBudget.setOnClickListener(v -> calculateBudget());
        pairedFields(budgetForm, "Your budget (₹)", budgetAmount, 1f, "Find buy quantity", calculateBudget, 1f);
        LinearLayout budgetAnswer = Ui.vertical(this); budgetAnswer.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14)); budgetAnswer.setBackground(Ui.roundRect(this, Ui.withAlpha(palette.accent, 18), 16, 1, Ui.withAlpha(palette.accent, 75)));
        budgetAnswer.addView(Ui.label(this, "YOU CAN BUY")); budgetResult = Ui.text(this, "Enter values to calculate", 23, palette.accent); budgetResult.setTypeface(Typeface.DEFAULT, Typeface.BOLD); budgetResult.setPadding(0, Ui.dp(this, 5), 0, 0); budgetAnswer.addView(budgetResult);
        budgetDetail = Ui.text(this, "The result uses the selected rate basis.", 12, palette.muted); budgetDetail.setPadding(0, Ui.dp(this, 4), 0, 0); budgetAnswer.addView(budgetDetail);
        budgetForm.addView(budgetAnswer, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 14, 0, 0)); budgetPanel.addView(budgetForm, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 10, 0, 0)); page.addView(budgetPanel);

        receiptPanel = Ui.vertical(this); receiptPanel.addView(panelHeading("Shopping receipt", "Select Edit to update an item, or Delete to remove it."));
        tape = Ui.vertical(this); receiptPanel.addView(tape);
        LinearLayout receiptActions = Ui.horizontal(this); Button share = Ui.secondary(this, "Share receipt"); share.setOnClickListener(v -> shareBill()); receiptActions.addView(share, new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1));
        Button saveReceipt = Ui.secondary(this, "Save receipt"); saveReceipt.setOnClickListener(v -> saveBill()); LinearLayout.LayoutParams saveReceiptParams = Ui.margins(this, 0, Ui.dp(this, 50), 8, 0, 0, 0); saveReceiptParams.weight = 1; receiptActions.addView(saveReceipt, saveReceiptParams);
        receiptPanel.addView(receiptActions, Ui.margins(this, Ui.MATCH, Ui.dp(this, 50), 0, 8, 0, 0)); page.addView(receiptPanel);

        page.addView(Ui.space(this, 12));
        buildBottomDock();
        showPanel(0);
    }

    private Button panelTab(String label, int panel) {
        Button button = Ui.button(this, label, palette.raised, palette.muted, false); button.setTextSize(12); button.setOnClickListener(v -> showPanel(panel)); return button;
    }

    private LinearLayout panelHeading(String title, String subtitle) {
        LinearLayout holder = Ui.vertical(this); TextView heading = Ui.heading(this, title); holder.addView(heading);
        TextView detail = Ui.text(this, subtitle, 13, palette.muted); detail.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 10)); holder.addView(detail); return holder;
    }

    private void groupHeader(LinearLayout parent, String step, String title, String detail) {
        LinearLayout row = Ui.horizontal(this); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge = Ui.text(this, step, 16, palette.accent); badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD); badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.roundRect(this, Ui.withAlpha(palette.accent, 20), 14, 1, Ui.withAlpha(palette.accent, 80)));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout copy = Ui.vertical(this); copy.setPadding(Ui.dp(this, 12), 0, 0, 0);
        TextView heading = Ui.text(this, title, 17, palette.text); heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD); copy.addView(heading);
        copy.addView(Ui.text(this, detail, 12, palette.muted)); row.addView(copy, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        parent.addView(row, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 10));
    }

    private void pairedFields(LinearLayout parent, String firstLabel, View firstInput, float firstWeight, String secondLabel, View secondInput, float secondWeight) {
        LinearLayout row = Ui.horizontal(this); row.setGravity(Gravity.TOP);
        LinearLayout first = Ui.vertical(this); field(first, firstLabel, firstInput); row.addView(first, new LinearLayout.LayoutParams(0, Ui.WRAP, firstWeight));
        LinearLayout second = Ui.vertical(this); field(second, secondLabel, secondInput); LinearLayout.LayoutParams secondParams = new LinearLayout.LayoutParams(0, Ui.WRAP, secondWeight); secondParams.setMargins(Ui.dp(this, 10), 0, 0, 0); row.addView(second, secondParams);
        parent.addView(row, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
    }

    private void showPanel(int requested) {
        activePanel = Math.max(0, Math.min(2, requested));
        if (addPanel == null) return;
        addPanel.setVisibility(activePanel == 0 ? View.VISIBLE : View.GONE); budgetPanel.setVisibility(activePanel == 1 ? View.VISIBLE : View.GONE); receiptPanel.setVisibility(activePanel == 2 ? View.VISIBLE : View.GONE);
        stylePanelTab(addTab, activePanel == 0); stylePanelTab(budgetTab, activePanel == 1); stylePanelTab(receiptTab, activePanel == 2);
        if (activePanel == 1 && budgetRate.getText().toString().trim().isEmpty() && !rate.getText().toString().trim().isEmpty()) { budgetRate.setText(rate.getText()); budgetRateUnit.setSelection(rateUnit.getSelectedItemPosition()); }
        if (pageScroll != null) pageScroll.smoothScrollTo(0, 0);
    }

    private void stylePanelTab(Button button, boolean selected) {
        int textColor = selected ? palette.accent : palette.muted, fill = selected ? Ui.withAlpha(palette.accent, 24) : palette.surface;
        button.setTextColor(textColor); button.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(Ui.withAlpha(textColor, 40)), Ui.roundRect(this, fill, 14, selected ? 1 : 0, Ui.withAlpha(palette.accent, 75)), null));
    }

    private void buildBottomDock() {
        LinearLayout dock = Ui.horizontal(this); dock.setGravity(Gravity.CENTER_VERTICAL); dock.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        dock.setBackgroundColor(palette.surface); dock.setElevation(Ui.dp(this, 8));
        LinearLayout total = Ui.vertical(this); total.addView(Ui.label(this, "TOTAL")); totalDockText = Ui.text(this, "₹0.00", 18, palette.accent); totalDockText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); totalDockText.setSingleLine(true); totalDockText.setAutoSizeTextTypeUniformWithConfiguration(11,18,1,TypedValue.COMPLEX_UNIT_SP); total.addView(totalDockText);
        dock.addView(total, new LinearLayout.LayoutParams(0, Ui.WRAP, .8f));
        addButton = Ui.primary(this, "Add item"); addButton.setOnClickListener(v -> addOrUpdate()); dock.addView(addButton, new LinearLayout.LayoutParams(0, Ui.dp(this, 54), 1.15f));
        Button saveBill = Ui.secondary(this, "Save receipt"); saveBill.setOnClickListener(v -> saveBill());
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(0, Ui.dp(this, 54), 1f); saveParams.setMargins(Ui.dp(this, 8), 0, 0, 0); dock.addView(saveBill, saveParams);
        rootLayout.addView(dock, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
    }

    private void quick(LinearLayout holder, String label, String value, String unit) {
        Button button = Ui.secondary(this, label); button.setLayoutParams(Ui.margins(this, Ui.WRAP, Ui.dp(this, 48), 0, 0, 8, 0));
        button.setOnClickListener(v -> { quantity.setText(value); select(quantityUnit, MarketMath.QUANTITY_UNITS, unit); }); holder.addView(button);
    }

    private void addOrUpdate() {
        try {
            if (editing < 0 && lines.size() >= 250) throw new IllegalArgumentException("One shopping session supports up to 250 items");
            BigDecimal enteredRate = Numbers.requireNonNegativeDecimal(rate.getText().toString(), "Rate");
            BigDecimal enteredQuantity = Numbers.requirePositiveDecimal(quantity.getText().toString(), "Quantity");
            String selectedRateUnit = (String) rateUnit.getSelectedItem(), selectedQuantityUnit = (String) quantityUnit.getSelectedItem();
            BigDecimal price = MarketMath.money(MarketMath.priceDecimal(enteredRate, selectedRateUnit, enteredQuantity, selectedQuantityUnit));
            String name = item.getText().toString().trim(); if (name.isEmpty()) name = "Item " + (editing >= 0 ? editing + 1 : lines.size() + 1);
            MarketLine line = new MarketLine(name, enteredRate, selectedRateUnit, enteredQuantity, selectedQuantityUnit, price);
            if (editing >= 0) { lines.set(editing, line); editing = -1; addButton.setText("Add item"); } else lines.add(line);
            saveRate(line); clearForm(); renderTape(); message("Added • ₹" + money(price));
        } catch (Exception error) { error(error); }
    }

    private void clearForm() { item.setText(""); quantity.setText(""); item.requestFocus(); }

    private void confirmClearSession() {
        boolean hasData = !lines.isEmpty() || !item.getText().toString().trim().isEmpty() || !rate.getText().toString().trim().isEmpty() || !quantity.getText().toString().trim().isEmpty() || !budgetRate.getText().toString().trim().isEmpty() || !budgetAmount.getText().toString().trim().isEmpty();
        if (!hasData) { resetSession(); return; }
        new AlertDialog.Builder(this).setTitle("Clear current calculation?").setMessage("This clears the item form, budget inputs, and receipt items. Saved history and saved market rates will remain unchanged.").setNegativeButton("Cancel", null).setPositiveButton("Clear all", (dialog, which) -> resetSession()).show();
    }

    private void resetSession() {
        if (deleteDialog != null && deleteDialog.isShowing()) deleteDialog.dismiss(); pendingDeleteIndex = -1; lines.clear(); editing = -1; restoring = true;
        item.setText(""); rate.setText(""); quantity.setText(""); budgetRate.setText(""); budgetAmount.setText(""); rateUnit.setSelection(0); quantityUnit.setSelection(0); budgetRateUnit.setSelection(0); restoring = false;
        budgetResult.setText("Enter values to calculate"); budgetDetail.setText("The result uses the selected rate basis."); addButton.setText(getString(R.string.add_item_action)); getSharedPreferences("market_draft", 0).edit().clear().apply(); renderTape(); showPanel(0); persistDraft(); message("Current market calculation cleared");
    }

    private void renderTape() {
        if (tape == null) return; tape.removeAllViews();
        for (int i = 0; i < lines.size(); i++) {
            final int index = i; MarketLine line = lines.get(i); LinearLayout row = Ui.card(this);
            LinearLayout head = Ui.horizontal(this); TextView name = Ui.text(this, (i + 1) + ". " + line.name, 15, palette.text); name.setTypeface(Typeface.DEFAULT, Typeface.BOLD); name.setMaxLines(2); head.addView(name, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
            TextView amount = Ui.text(this, "₹" + money(line.price), 18, palette.accent); amount.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); amount.setSingleLine(true); amount.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,TypedValue.COMPLEX_UNIT_SP); head.addView(amount,new LinearLayout.LayoutParams(Ui.dp(this,120),Ui.WRAP)); row.addView(head);
            row.addView(Ui.text(this, "₹" + fmt(line.rate) + " " + line.rateUnit + " × " + MarketMath.quantityDisplay(line.quantity, line.quantityUnit), 13, palette.muted), Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 5, 0, 0));
            LinearLayout actions = Ui.horizontal(this); Button edit = Ui.secondary(this, "Edit"); edit.setOnClickListener(v -> editLine(index)); actions.addView(edit, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
            Button remove = Ui.danger(this, "Delete"); remove.setOnClickListener(v -> showDeleteConfirmation(index));
            LinearLayout.LayoutParams removeParams = Ui.margins(this, 0, Ui.dp(this, 46), 8, 0, 0, 0); removeParams.weight = 1; actions.addView(remove, removeParams); row.addView(actions, Ui.margins(this, Ui.MATCH, Ui.dp(this, 46), 0, 10, 0, 0));
            tape.addView(row, Ui.margins(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 9));
        }
        if (lines.isEmpty()) tape.addView(Ui.text(this, "Your item-by-item calculation will appear here.", 14, palette.muted), Ui.margins(this, Ui.MATCH, Ui.WRAP, 4, 4, 4, 12));
        renderTotals();
    }

    private void renderTotals() {
        if (totalText == null) return;
        BigDecimal exact = total();
        totalText.setText("₹" + money(exact));
        countText.setText(lines.isEmpty() ? "No items added" : lines.size() + (lines.size() == 1 ? " item" : " items") + " in this calculation");
        if (receiptTab != null) receiptTab.setText(lines.isEmpty() ? "Receipt" : "Receipt (" + lines.size() + ")");
        if (totalDockText != null) totalDockText.setText("₹" + money(exact));
    }

    private void editLine(int index) {
        MarketLine line = lines.get(index); editing = index; restoring = true;
        item.setText(line.name); rate.setText(fmt(line.rate)); select(rateUnit, MarketMath.RATE_UNITS, line.rateUnit); quantity.setText(fmt(line.quantity)); select(quantityUnit, MarketMath.QUANTITY_UNITS, line.quantityUnit);
        restoring = false; addButton.setText("Update item"); showPanel(0); item.requestFocus(); if (pageScroll != null) pageScroll.smoothScrollTo(0, Ui.dp(this, 150));
    }

    private void calculateBudget() {
        try {
            BigDecimal enteredRate = Numbers.requirePositiveDecimal(budgetRate.getText().toString(), "Rate");
            BigDecimal enteredBudget = Numbers.requireNonNegativeDecimal(budgetAmount.getText().toString(), "Budget");
            String selectedUnit = (String) budgetRateUnit.getSelectedItem();
            BigDecimal base = MarketMath.quantityForBudgetDecimal(enteredRate, selectedUnit, enteredBudget);
            String result = MarketMath.reverseQuantityLabel(base, selectedUnit); String detail = "₹" + money(enteredBudget) + " budget at ₹" + fmt(enteredRate) + " " + selectedUnit;
            budgetResult.setText(result); budgetDetail.setText(detail); save("market", "Budget to quantity", detail, result); persistDraft();
        } catch (Exception error) { error(error); }
    }

    private void showDeleteConfirmation(int index) {
        if(index<0||index>=lines.size()){pendingDeleteIndex=-1;return;}
        if(deleteDialog!=null&&deleteDialog.isShowing())deleteDialog.dismiss();
        pendingDeleteIndex=index;
        deleteDialog=new AlertDialog.Builder(this).setTitle("Delete this item?").setMessage(lines.get(index).name+" will be removed from this shopping list.").setNegativeButton("Cancel",(dialog,which)->pendingDeleteIndex=-1).setPositiveButton("Delete",(dialog,which)->{
            int target=pendingDeleteIndex;pendingDeleteIndex=-1;
            if(target>=0&&target<lines.size()){
                lines.remove(target);
                if(editing==target){editing=-1;addButton.setText("Add item");}else if(editing>target)editing--;
                renderTape();persistDraft();
            }
        }).create();
        deleteDialog.setOnCancelListener(dialog->pendingDeleteIndex=-1);
        deleteDialog.show();
    }

    private void shareBill() {
        try {
            String text=formattedReceipt();
            Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_SUBJECT,"Market shopping list");send.putExtra(Intent.EXTRA_TEXT,text);
            startActivity(Intent.createChooser(send,"Share receipt"));
        } catch(Exception error) { error(error); }
    }

    private void saveBill() {
        try {String detail=formattedReceipt();save("market", "Market purchase · " + lines.size() + " items", detail, "₹" + money(total()));persistDraft();message("Receipt saved");}
        catch(Exception error){error(error);}
    }

    private String formattedReceipt() {
        ArrayList<MarketReceiptFormatter.Line> receiptLines=new ArrayList<MarketReceiptFormatter.Line>();
        for(MarketLine line:lines){String calculation="₹"+fmt(line.rate)+" "+line.rateUnit+" × "+MarketMath.quantityDisplay(line.quantity,line.quantityUnit);receiptLines.add(new MarketReceiptFormatter.Line(line.name,calculation,line.price));}
        BigDecimal exact=total();return MarketReceiptFormatter.format(receiptLines,exact,"Exact paise",exact,null);
    }

    private BigDecimal total() { BigDecimal result = BigDecimal.ZERO; for (MarketLine line : lines) result = result.add(line.price); return result.setScale(2); }

    private void saveRate(MarketLine line) {
        if (line.name.startsWith("Item ")) return; Set<String> names = new HashSet<String>(getSharedPreferences("market_rates", 0).getStringSet("names", Collections.<String>emptySet())); names.add(line.name);
        getSharedPreferences("market_rates", 0).edit().putStringSet("names", names).putString("rate_" + key(line.name), line.rate.toPlainString() + "|" + line.rateUnit).apply();
    }

    private void showSavedRates() {
        Set<String> set = getSharedPreferences("market_rates", 0).getStringSet("names", Collections.<String>emptySet()); if (set.isEmpty()) { message("Named items will appear here after you add them"); return; }
        List<String> names = new ArrayList<String>(set); Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        new AlertDialog.Builder(this).setTitle("Saved market rates").setItems(names.toArray(new String[0]), (dialog, which) -> { String name = names.get(which), stored = getSharedPreferences("market_rates", 0).getString("rate_" + key(name), ""); String[] parts = stored.split("\\|", 2); if (parts.length == 2) { item.setText(name); rate.setText(parts[0]); select(rateUnit, MarketMath.RATE_UNITS, parts[1]); } }).setNegativeButton("Close", null).show();
    }

    private String key(String value) { return Base64.encodeToString(value.trim().toLowerCase().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP | Base64.URL_SAFE); }
    private void select(Spinner spinner, String[] values, String wanted) { for (int i = 0; i < values.length; i++) if (values[i].equals(wanted)) { spinner.setSelection(i); return; } }

    @Override protected void onPause() { persistDraft(); super.onPause(); }

    @Override protected void onSaveInstanceState(Bundle outState){persistDraft();super.onSaveInstanceState(outState);outState.putInt("active_panel",activePanel);outState.putInt("pending_delete",pendingDeleteIndex);}

    @Override protected void onDestroy(){if(deleteDialog!=null&&deleteDialog.isShowing())deleteDialog.dismiss();deleteDialog=null;super.onDestroy();}

    private void persistDraft() {
        if (item == null) return; StringBuilder data = new StringBuilder();
        for (MarketLine line : lines) { if (data.length() > 0) data.append(';'); data.append(enc(line.name)).append(',').append(line.rate.toPlainString()).append(',').append(indexOf(MarketMath.RATE_UNITS, line.rateUnit)).append(',').append(line.quantity.toPlainString()).append(',').append(indexOf(MarketMath.QUANTITY_UNITS, line.quantityUnit)); }
        getSharedPreferences("market_draft", 0).edit().putString("lines", data.toString()).putString("item", item.getText().toString()).putString("rate", rate.getText().toString()).putString("quantity", quantity.getText().toString()).putInt("rate_unit", rateUnit.getSelectedItemPosition()).putInt("quantity_unit", quantityUnit.getSelectedItemPosition()).putInt("editing", editing).putString("budget_rate", budgetRate.getText().toString()).putInt("budget_rate_unit", budgetRateUnit.getSelectedItemPosition()).putString("budget_amount", budgetAmount.getText().toString()).putString("budget_result", budgetResult.getText().toString()).putString("budget_detail", budgetDetail.getText().toString()).remove("rounding").remove("paid").apply();
    }

    private void restoreDraft() {
        restoring = true; lines.clear(); String data = getSharedPreferences("market_draft", 0).getString("lines", "");
        if (!data.isEmpty()) for (String encoded : data.split(";")) { try { String[] part = encoded.split(","); String name = dec(part[0]); BigDecimal r = new BigDecimal(part[1]); String ru = MarketMath.RATE_UNITS[Integer.parseInt(part[2])]; BigDecimal q = new BigDecimal(part[3]); String qu = MarketMath.QUANTITY_UNITS[Integer.parseInt(part[4])]; BigDecimal price = MarketMath.money(MarketMath.priceDecimal(r, ru, q, qu)); lines.add(new MarketLine(name, r, ru, q, qu, price)); } catch (Exception ignored) {} }
        item.setText(getSharedPreferences("market_draft", 0).getString("item", "")); rate.setText(getSharedPreferences("market_draft", 0).getString("rate", "")); quantity.setText(getSharedPreferences("market_draft", 0).getString("quantity", ""));
        rateUnit.setSelection(safeIndex(getSharedPreferences("market_draft", 0).getInt("rate_unit", 0), MarketMath.RATE_UNITS)); quantityUnit.setSelection(safeIndex(getSharedPreferences("market_draft", 0).getInt("quantity_unit", 0), MarketMath.QUANTITY_UNITS)); budgetRate.setText(getSharedPreferences("market_draft", 0).getString("budget_rate", "")); budgetRateUnit.setSelection(safeIndex(getSharedPreferences("market_draft", 0).getInt("budget_rate_unit", 0), MarketMath.RATE_UNITS)); budgetAmount.setText(getSharedPreferences("market_draft", 0).getString("budget_amount", "")); budgetResult.setText(getSharedPreferences("market_draft", 0).getString("budget_result", "Enter values to calculate")); budgetDetail.setText(getSharedPreferences("market_draft", 0).getString("budget_detail", "The result uses the selected rate basis."));
        editing = getSharedPreferences("market_draft", 0).getInt("editing", -1); if (editing < 0 || editing >= lines.size()) editing = -1; if (editing >= 0) addButton.setText("Update item"); rateUnit.post(() -> restoring = false);
    }

    private int safeIndex(int index, String[] values) { return index < 0 || index >= values.length ? 0 : index; }
    private int indexOf(String[] values, String value) { for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return i; return 0; }
    private String enc(String value) { return Base64.encodeToString(value.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP | Base64.URL_SAFE); }
    private String dec(String value) { return new String(Base64.decode(value, Base64.NO_WRAP | Base64.URL_SAFE), StandardCharsets.UTF_8); }

    private static final class MarketLine {
        final String name, rateUnit, quantityUnit; final BigDecimal rate, quantity, price;
        MarketLine(String name, BigDecimal rate, String rateUnit, BigDecimal quantity, String quantityUnit, BigDecimal price) { this.name = name; this.rate = rate; this.rateUnit = rateUnit; this.quantity = quantity; this.quantityUnit = quantityUnit; this.price = price; }
    }
}
