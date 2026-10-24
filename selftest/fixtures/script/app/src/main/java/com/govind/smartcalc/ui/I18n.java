package com.govind.smartcalc.ui;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import com.govind.smartcalc.R;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class I18n {
    private static final Map<String,Integer> IDS = new HashMap<String,Integer>();
    private static final Map<Integer,String> ENGLISH = new HashMap<Integer,String>();
    private static final Map<Integer,String> HINGLISH = new HashMap<Integer,String>();
    static {
        put("Home",R.string.nav_home); put("History",R.string.nav_history); put("Favorites",R.string.nav_favorites); put("Settings",R.string.nav_settings);
        put("Search calculators",R.string.search_calculators); put("Search values or results…",R.string.search_values); put("Quick launch",R.string.quick_start);
        put("Open Market Calculator",R.string.open_market); put("Open Calculator",R.string.open_calculator); put("Categories",R.string.categories); put("Recent calculations",R.string.recent_calculations); put("Choose one calculator",R.string.choose_calculator);
        put("Add an item",R.string.add_item_heading); put("Item name (optional)",R.string.item_name); put("Market rate (₹)",R.string.market_rate); put("Rate unit",R.string.rate_unit); put("Quantity",R.string.quantity); put("Quantity unit",R.string.quantity_unit); put("QUICK QUANTITY",R.string.quick_quantity);
        put("Add to shopping",R.string.add_to_shopping); put("Budget quantity",R.string.budget_quantity); put("Saved rates",R.string.saved_rates); put("Shopping tape",R.string.shopping_tape); put("Payment",R.string.payment); put("Paid (₹)",R.string.paid); put("Calculate change",R.string.calculate_change); put("Save shopping calculation",R.string.save_shopping);
        put("Scientific",R.string.scientific); put("Standard",R.string.standard); put("Calculate percentage",R.string.calculate_percentage); put("Calculation type",R.string.calculation_type); put("RESULT",R.string.result); put("CONVERTED VALUE",R.string.converted_value); put("Calculate",R.string.calculate); put("Convert",R.string.convert); put("Swap units",R.string.swap_units);
        put("Calculator",R.string.calculator); put("Category",R.string.category); put("From",R.string.from); put("To",R.string.to); put("Save settings",R.string.save_settings); put("Theme",R.string.theme); put("App language",R.string.app_language); put("Maximum decimal places",R.string.max_decimals); put("Clear all calculation history",R.string.clear_history); put("Clear all",R.string.clear_all);
        put("Edit",R.string.edit); put("Delete",R.string.delete); put("Done",R.string.done); put("Close",R.string.close); put("Appearance",R.string.appearance); put("Data & privacy",R.string.data_privacy); put("About",R.string.about); put("No items added",R.string.no_items);
        put("EXACT SHOPPING TOTAL",R.string.exact_total); put("Cash rounding",R.string.cash_rounding); put("PAYABLE",R.string.payable); put("Add item",R.string.add_item_action); put("Save bill",R.string.save_bill); put("Share list",R.string.share_list); put("Amount paid",R.string.amount_paid); put("Rate",R.string.rate); put("Budget amount",R.string.budget_amount); put("Your budget (₹)",R.string.your_budget); put("Rate (₹)",R.string.rate_currency); put("Update item",R.string.update_item);
        put("Date of birth",R.string.date_of_birth); put("Age on date",R.string.age_on_date); put("First date",R.string.first_date); put("Second date",R.string.second_date); put("Starting date",R.string.starting_date); put("Days",R.string.days); put("Operation",R.string.operation); put("Enter value",R.string.enter_value);
    }
    private I18n() {}
    private static void put(String source,int id){IDS.put(source,id);}

    public static Context localizedContext(Context context) {
        try {
            Configuration configuration=new Configuration(context.getResources().getConfiguration());
            configuration.setLocale(locale(context));
            return context.createConfigurationContext(configuration);
        } catch(RuntimeException|LinkageError ignored) {
            return context;
        }
    }

    public static Locale locale(Context context) {
        String language;
        try{language=context.getSharedPreferences("settings",0).getString("language","Hinglish");}
        catch(ClassCastException corruptValue){context.getSharedPreferences("settings",0).edit().remove("language").apply();language="Hinglish";}
        return "English".equals(language)?Locale.ENGLISH:Locale.forLanguageTag("en-IN");
    }

    public static boolean applyPlatformLocale(Context context,String language) {
        if(Build.VERSION.SDK_INT<Build.VERSION_CODES.TIRAMISU)return false;
        try{return Api33Locale.apply(context,language);}
        catch(RuntimeException|LinkageError ignored){return false;}
    }

    /* Kept in a nested class so Android 12 never has to resolve LocaleManager. */
    @android.annotation.TargetApi(Build.VERSION_CODES.TIRAMISU)
    private static final class Api33Locale {
        private Api33Locale() {}
        static boolean apply(Context context,String language) {
            LocaleManager manager=context.getSystemService(LocaleManager.class);
            if(manager==null)return false;
            String tag="English".equals(language)?"en":"en-IN";
            LocaleList locales=LocaleList.forLanguageTags(tag);
            if(tag.equals(manager.getApplicationLocales().toLanguageTags()))return false;
            manager.setApplicationLocales(locales);
            return true;
        }
    }

    static synchronized String text(Context context,String source) {
        if(source==null)return null; Integer id=IDS.get(source); if(id==null)return source;
        String language;
        try{language=context.getSharedPreferences("settings",0).getString("language","Hinglish");}
        catch(ClassCastException corruptValue){context.getSharedPreferences("settings",0).edit().remove("language").apply();language="Hinglish";}
        if(language==null)language="Hinglish";
        Map<Integer,String> cache="English".equals(language)?ENGLISH:HINGLISH; String cached=cache.get(id); if(cached!=null)return cached;
        Configuration configuration=new Configuration(context.getResources().getConfiguration()); configuration.setLocale("English".equals(language)?Locale.ENGLISH:Locale.forLanguageTag("en-IN"));
        String value=context.createConfigurationContext(configuration).getString(id); cache.put(id,value); return value;
    }
}
