package com.govind.smartcalc.math;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ConversionEngine {
    private static final LinkedHashMap<String, LinkedHashMap<String, Double>> DATA = new LinkedHashMap<String, LinkedHashMap<String, Double>>();
    static {
        add("Weight", new String[]{"Milligram", "Gram", "Kilogram", "Quintal", "Tonne", "Pound", "Ounce"}, new double[]{.001, 1, 1000, 100000, 1000000, 453.59237, 28.349523125});
        add("Length", new String[]{"Millimetre", "Centimetre", "Metre", "Kilometre", "Inch", "Foot", "Yard", "Mile"}, new double[]{.001, .01, 1, 1000, .0254, .3048, .9144, 1609.344});
        add("Area", new String[]{"Square metre", "Square kilometre", "Square foot", "Square yard", "Acre", "Hectare"}, new double[]{1, 1000000, .09290304, .83612736, 4046.8564224, 10000});
        add("Volume", new String[]{"Millilitre", "Litre", "Cubic metre", "Teaspoon", "Tablespoon", "US gallon"}, new double[]{.001, 1, 1000, .0049289216, .0147867648, 3.785411784});
        DATA.put("Temperature", new LinkedHashMap<String, Double>());
        add("Speed", new String[]{"Metre/second", "Kilometre/hour", "Mile/hour", "Knot"}, new double[]{1, 0.2777777778, 0.44704, 0.5144444444});
        add("Time", new String[]{"Millisecond", "Second", "Minute", "Hour", "Day", "Week", "Year"}, new double[]{.001, 1, 60, 3600, 86400, 604800, 31557600});
        add("Data", new String[]{"Byte", "Kilobyte", "Megabyte", "Gigabyte", "Terabyte"}, new double[]{1, 1024, 1048576, 1073741824d, 1099511627776d});
    }

    private ConversionEngine() {}

    private static void add(String category, String[] names, double[] factors) {
        LinkedHashMap<String, Double> units = new LinkedHashMap<String, Double>();
        for (int i = 0; i < names.length; i++) units.put(names[i], factors[i]);
        DATA.put(category, units);
    }

    public static String[] categories() {
        return DATA.keySet().toArray(new String[0]);
    }

    public static String[] units(String category) {
        if ("Temperature".equals(category)) return new String[]{"Celsius", "Fahrenheit", "Kelvin"};
        Map<String, Double> units = DATA.get(category);
        return units == null ? new String[0] : units.keySet().toArray(new String[0]);
    }

    public static double convert(String category, String from, String to, double value) {
        if ("Temperature".equals(category)) return convertTemperature(from, to, value);
        Map<String, Double> units = DATA.get(category);
        if (units == null || !units.containsKey(from) || !units.containsKey(to)) throw new IllegalArgumentException("Unsupported conversion");
        return value * units.get(from) / units.get(to);
    }

    private static double convertTemperature(String from, String to, double value) {
        double celsius;
        if ("Celsius".equals(from)) celsius = value;
        else if ("Fahrenheit".equals(from)) celsius = (value - 32) * 5d / 9d;
        else if ("Kelvin".equals(from)) celsius = value - 273.15;
        else throw new IllegalArgumentException("Unsupported temperature unit");
        if ("Celsius".equals(to)) return celsius;
        if ("Fahrenheit".equals(to)) return celsius * 9d / 5d + 32;
        if ("Kelvin".equals(to)) return celsius + 273.15;
        throw new IllegalArgumentException("Unsupported temperature unit");
    }
}
