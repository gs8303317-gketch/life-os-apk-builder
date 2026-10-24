package com.govind.smartcalc.math;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;

public final class MarketMath {
    // Keep existing entries in the same order because market drafts persist their indexes.
    public static final String[] RATE_UNITS = {"per kg", "per 100 g", "per paav (250 g)", "per 500 g", "per litre", "per 100 ml", "per 500 ml", "per piece", "per dozen", "per gram"};
    public static final String[] QUANTITY_UNITS = {"g", "kg", "paav (250 g)", "aadha kg (500 g)", "pauna kg (750 g)", "sawa kg (1250 g)", "dedh kg (1500 g)", "paune 2 kg (1750 g)", "dhai kg (2500 g)", "ml", "litre", "piece", "dozen"};
    public static final String[] ROUNDING_MODES = {"Exact paise", "Nearest ₹1", "Nearest ₹0.50"};
    private static final MathContext MC = new MathContext(24, RoundingMode.HALF_UP);

    private MarketMath() {}

    public static BigDecimal priceDecimal(BigDecimal rate, String rateUnit, BigDecimal quantity, String quantityUnit) {
        requireNonNegative(rate, "Rate"); requireNonNegative(quantity, "Quantity");
        Unit rateBase = rateUnit(rateUnit); Unit qty = quantityUnit(quantityUnit);
        if (rateBase.dimension != qty.dimension) throw new IllegalArgumentException("Rate and quantity units do not match");
        return rate.multiply(quantity, MC).multiply(qty.factor, MC).divide(rateBase.factor, 12, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    public static double price(double rate, String rateUnit, double quantity, String quantityUnit) {
        return priceDecimal(BigDecimal.valueOf(rate), rateUnit, BigDecimal.valueOf(quantity), quantityUnit).doubleValue();
    }

    public static BigDecimal quantityForBudgetDecimal(BigDecimal rate, String rateUnit, BigDecimal budget) {
        if (rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) throw new IllegalArgumentException("Rate must be greater than zero");
        requireNonNegative(budget, "Budget");
        return budget.multiply(rateUnit(rateUnit).factor, MC).divide(rate, 12, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    public static double quantityForBudget(double rate, String rateUnit, double budget) {
        return quantityForBudgetDecimal(BigDecimal.valueOf(rate), rateUnit, BigDecimal.valueOf(budget)).doubleValue();
    }

    public static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }

    public static BigDecimal payable(BigDecimal exactTotal, String roundingMode) {
        BigDecimal exact = money(exactTotal);
        if ("Nearest ₹1".equals(roundingMode)) return exact.setScale(0, RoundingMode.HALF_UP).setScale(2);
        if ("Nearest ₹0.50".equals(roundingMode)) {
            BigDecimal half = new BigDecimal("0.50");
            return exact.divide(half, 0, RoundingMode.HALF_UP).multiply(half).setScale(2);
        }
        return exact;
    }

    public static String reverseQuantityLabel(BigDecimal baseQuantity, String rateUnit) {
        Dimension dimension = rateUnit(rateUnit).dimension;
        if (dimension == Dimension.WEIGHT) {
            if (baseQuantity.compareTo(new BigDecimal("1000")) >= 0) return Numbers.format(baseQuantity.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP), 3) + " kg (" + Numbers.format(baseQuantity, 3) + " g)";
            return Numbers.format(baseQuantity, 3) + " g";
        }
        if (dimension == Dimension.VOLUME) {
            if (baseQuantity.compareTo(new BigDecimal("1000")) >= 0) return Numbers.format(baseQuantity.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP), 3) + " litre (" + Numbers.format(baseQuantity, 3) + " ml)";
            return Numbers.format(baseQuantity, 3) + " ml";
        }
        BigDecimal[] dozen = baseQuantity.divideAndRemainder(new BigDecimal("12"));
        if (dozen[1].compareTo(BigDecimal.ZERO) == 0) return Numbers.format(dozen[0], 3) + " dozen";
        return Numbers.format(baseQuantity, 3) + " piece";
    }

    public static String reverseQuantityLabel(double baseQuantity, String rateUnit) { return reverseQuantityLabel(BigDecimal.valueOf(baseQuantity), rateUnit); }
    public static String quantityDisplay(BigDecimal value, String unit) { return Numbers.format(value, 4) + " " + unit; }
    public static String quantityDisplay(double value, String unit) { return quantityDisplay(BigDecimal.valueOf(value), unit); }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) throw new IllegalArgumentException(label + " cannot be negative");
    }

    private static Unit rateUnit(String label) {
        String value = label.toLowerCase(Locale.US);
        if (value.equals("per gram")) return new Unit(Dimension.WEIGHT, "1");
        if (value.contains("100 g")) return new Unit(Dimension.WEIGHT, "100");
        if (value.contains("paav")) return new Unit(Dimension.WEIGHT, "250");
        if (value.contains("500 g")) return new Unit(Dimension.WEIGHT, "500");
        if (value.contains("kg")) return new Unit(Dimension.WEIGHT, "1000");
        if (value.contains("100 ml")) return new Unit(Dimension.VOLUME, "100");
        if (value.contains("500 ml")) return new Unit(Dimension.VOLUME, "500");
        if (value.contains("litre")) return new Unit(Dimension.VOLUME, "1000");
        if (value.contains("dozen")) return new Unit(Dimension.COUNT, "12");
        if (value.contains("piece")) return new Unit(Dimension.COUNT, "1");
        throw new IllegalArgumentException("Unsupported rate unit");
    }

    private static Unit quantityUnit(String label) {
        String value = label.toLowerCase(Locale.US);
        if (value.equals("g")) return new Unit(Dimension.WEIGHT, "1");
        if (value.equals("kg")) return new Unit(Dimension.WEIGHT, "1000");
        if (value.startsWith("paav")) return new Unit(Dimension.WEIGHT, "250");
        if (value.startsWith("aadha")) return new Unit(Dimension.WEIGHT, "500");
        if (value.startsWith("pauna")) return new Unit(Dimension.WEIGHT, "750");
        if (value.startsWith("sawa")) return new Unit(Dimension.WEIGHT, "1250");
        if (value.startsWith("dedh")) return new Unit(Dimension.WEIGHT, "1500");
        if (value.startsWith("paune 2")) return new Unit(Dimension.WEIGHT, "1750");
        if (value.startsWith("dhai")) return new Unit(Dimension.WEIGHT, "2500");
        if (value.equals("ml")) return new Unit(Dimension.VOLUME, "1");
        if (value.equals("litre")) return new Unit(Dimension.VOLUME, "1000");
        if (value.equals("piece")) return new Unit(Dimension.COUNT, "1");
        if (value.equals("dozen")) return new Unit(Dimension.COUNT, "12");
        throw new IllegalArgumentException("Unsupported quantity unit");
    }

    private enum Dimension { WEIGHT, VOLUME, COUNT }
    private static final class Unit {
        final Dimension dimension; final BigDecimal factor;
        Unit(Dimension dimension, String factor) { this.dimension = dimension; this.factor = new BigDecimal(factor); }
    }
}
