package com.govind.smartcalc.math;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

public final class Numbers {
    private Numbers() {}

    public static String format(double value) { return format(value, 4); }

    public static String format(double value, int precision) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "—";
        return format(BigDecimal.valueOf(Math.abs(value) < 0.0000000001d ? 0d : value), precision);
    }

    public static String format(BigDecimal value, int precision) {
        if (value == null) return "—";
        BigDecimal decimal = value.setScale(Math.max(0, precision), RoundingMode.HALF_UP).stripTrailingZeros();
        if (decimal.compareTo(BigDecimal.ZERO) == 0) return "0";
        return decimal.toPlainString();
    }

    public static String money(BigDecimal value) {
        if (value == null) return "—";
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    public static double requirePositive(String raw, String label) {
        double value = parse(raw, label);
        if (value <= 0) throw new IllegalArgumentException(label + " must be greater than zero");
        return value;
    }

    public static double requireNonNegative(String raw, String label) {
        double value = parse(raw, label);
        if (value < 0) throw new IllegalArgumentException(label + " cannot be negative");
        return value;
    }

    public static BigDecimal requirePositiveDecimal(String raw, String label) {
        BigDecimal value = parseDecimal(raw, label);
        if (value.compareTo(BigDecimal.ZERO) <= 0) throw new IllegalArgumentException(label + " must be greater than zero");
        return value;
    }

    public static BigDecimal requireNonNegativeDecimal(String raw, String label) {
        BigDecimal value = parseDecimal(raw, label);
        if (value.compareTo(BigDecimal.ZERO) < 0) throw new IllegalArgumentException(label + " cannot be negative");
        return value;
    }

    public static double parse(String raw, String label) {
        return parseDecimal(raw, label).doubleValue();
    }

    public static BigDecimal parseDecimal(String raw, String label) {
        if (raw == null || raw.trim().isEmpty()) throw new IllegalArgumentException("Enter " + label.toLowerCase(Locale.US));
        try {
            String cleaned = raw.trim().replace(",", "");
            if (cleaned.length() > 128) throw new NumberFormatException();
            BigDecimal value = new BigDecimal(cleaned);
            if (value.precision() > 100 || value.scale() < -100 || value.scale() > 100) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException error) { throw new IllegalArgumentException(label + " is not a valid number"); }
    }
}
