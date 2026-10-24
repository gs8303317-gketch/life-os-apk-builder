package com.govind.smartcalc.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class ToolRegistry {
    public static final String DAILY = "Daily & Market";
    public static final String MATH = "Math";
    public static final String DATE = "Date & Time";
    public static final String MONEY = "Finance";
    public static final String CONVERT = "Converters";
    public static final String HEALTH = "Everyday Utilities";

    private static final Tool[] TOOLS = {
        new Tool("market", "₹/kg", "Market Price", "Paav, grams, kilograms, litres, pieces, and shopping totals", DAILY),
        new Tool("calculator", "123", "Calculator", "Standard and scientific calculations", MATH),
        new Tool("percentage", "%", "Percentage", "Percentage of a value, proportional percentage, and percentage change", MATH),
        new Tool("average", "AVG", "Average", "Average and sum of many values", MATH),
        new Tool("ratio", "A:B", "Ratio", "Simplify and scale a ratio", MATH),
        new Tool("age", "AGE", "Age Calculator", "Exact age and next birthday", DATE),
        new Tool("date", "DAY", "Date Calculator", "Date difference, working days, and date adjustment", DATE),
        new Tool("discount", "OFF", "Discount & GST", "Final bill after discount and tax", MONEY),
        new Tool("profit", "P/L", "Profit / Loss", "Amount, margin and percentage", MONEY),
        new Tool("emi", "EMI", "Loan EMI", "Monthly EMI, interest and total payment", MONEY),
        new Tool("interest", "SI", "Simple Interest", "Interest and maturity amount", MONEY),
        new Tool("compound", "CI", "Compound Interest", "Compounded growth and maturity", MONEY),
        new Tool("split", "SPL", "Bill Split & Tip", "Tip and fair per-person amount", MONEY),
        new Tool("converter", "⇄", "Unit Converter", "Weight, length, temperature, data, and more", CONVERT),
        new Tool("fuel", "KM", "Fuel Mileage", "Mileage, fuel need and trip cost", HEALTH),
        new Tool("bmi", "BMI", "BMI Calculator", "Body mass index and category", HEALTH)
    };

    private ToolRegistry() {}

    public static List<Tool> all() { return Arrays.asList(TOOLS); }

    public static String[] categories() { return new String[]{DAILY, MATH, DATE, MONEY, CONVERT, HEALTH}; }

    public static List<Tool> inCategory(String category) {
        ArrayList<Tool> result = new ArrayList<Tool>();
        for (Tool tool : TOOLS) if (tool.category.equals(category)) result.add(tool);
        return result;
    }

    public static List<Tool> search(String query) {
        String wanted = query == null ? "" : query.trim().toLowerCase(Locale.US);
        ArrayList<Tool> result = new ArrayList<Tool>();
        for (Tool tool : TOOLS) {
            if (wanted.isEmpty() || (tool.title + " " + tool.subtitle + " " + tool.category).toLowerCase(Locale.US).contains(wanted)) result.add(tool);
        }
        return result;
    }

    public static Tool find(String id) {
        for (Tool tool : TOOLS) if (tool.id.equals(id)) return tool;
        return TOOLS[0];
    }
}
