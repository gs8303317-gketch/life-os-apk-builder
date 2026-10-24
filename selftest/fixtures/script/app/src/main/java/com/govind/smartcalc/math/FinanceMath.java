package com.govind.smartcalc.math;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class FinanceMath {
    private static final MathContext MC = new MathContext(34, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");
    private FinanceMath() {}

    public static double percentOf(double percent, double value) { return value * percent / 100d; }
    public static BigDecimal percentOf(BigDecimal percent, BigDecimal value) { return value.multiply(percent, MC).divide(HUNDRED, MC); }
    public static double whatPercent(double part, double total) {
        if (total == 0) throw new IllegalArgumentException("Total cannot be zero");
        return part * 100d / total;
    }
    public static BigDecimal whatPercent(BigDecimal part, BigDecimal total) {
        if (total.compareTo(BigDecimal.ZERO) == 0) throw new IllegalArgumentException("Total cannot be zero");
        return part.multiply(HUNDRED, MC).divide(total, 16, RoundingMode.HALF_UP);
    }
    public static double percentChange(double oldValue, double newValue) {
        if (oldValue == 0) throw new IllegalArgumentException("Old value cannot be zero");
        return (newValue - oldValue) * 100d / Math.abs(oldValue);
    }
    public static BigDecimal percentChange(BigDecimal oldValue, BigDecimal newValue) {
        if (oldValue.compareTo(BigDecimal.ZERO) == 0) throw new IllegalArgumentException("Old value cannot be zero");
        return newValue.subtract(oldValue, MC).multiply(HUNDRED, MC).divide(oldValue.abs(), 16, RoundingMode.HALF_UP);
    }
    public static double emi(double principal, double annualRatePercent, int months) {
        if (principal <= 0 || months <= 0 || annualRatePercent < 0) throw new IllegalArgumentException("Enter valid loan values");
        if (annualRatePercent == 0) return principal / months;
        double monthlyRate = annualRatePercent / 1200d;
        double power = Math.pow(1 + monthlyRate, months);
        return principal * monthlyRate * power / (power - 1);
    }
    public static BigDecimal emi(BigDecimal principal, BigDecimal annualRatePercent, int months) {
        if (principal == null || principal.compareTo(BigDecimal.ZERO) <= 0 || months <= 0 || annualRatePercent == null || annualRatePercent.compareTo(BigDecimal.ZERO) < 0) throw new IllegalArgumentException("Enter valid loan values");
        if (months > 100000) throw new IllegalArgumentException("Tenure is too large");
        if (annualRatePercent.compareTo(BigDecimal.ZERO) == 0) return principal.divide(BigDecimal.valueOf(months), 16, RoundingMode.HALF_UP);
        BigDecimal monthlyRate = annualRatePercent.divide(TWELVE_HUNDRED, MC);
        BigDecimal power = BigDecimal.ONE.add(monthlyRate, MC).pow(months, MC);
        return principal.multiply(monthlyRate, MC).multiply(power, MC).divide(power.subtract(BigDecimal.ONE, MC), 16, RoundingMode.HALF_UP);
    }
    public static double simpleInterest(double principal, double annualRate, double years) {
        return principal * annualRate * years / 100d;
    }
    public static BigDecimal simpleInterest(BigDecimal principal, BigDecimal annualRate, BigDecimal years) { return principal.multiply(annualRate, MC).multiply(years, MC).divide(HUNDRED, MC); }
    public static double compoundAmount(double principal, double annualRate, double years, int compoundsPerYear) {
        if (compoundsPerYear <= 0) throw new IllegalArgumentException("Compounding frequency must be positive");
        return principal * Math.pow(1 + annualRate / (100d * compoundsPerYear), compoundsPerYear * years);
    }
    public static BigDecimal compoundAmount(BigDecimal principal, BigDecimal annualRate, BigDecimal years, int compoundsPerYear) {
        if (principal == null || principal.compareTo(BigDecimal.ZERO) < 0 || annualRate == null || annualRate.compareTo(BigDecimal.ZERO) < 0 || years == null || years.compareTo(BigDecimal.ZERO) < 0 || compoundsPerYear <= 0) throw new IllegalArgumentException("Enter valid compound-interest values");
        BigDecimal base = BigDecimal.ONE.add(annualRate.divide(HUNDRED.multiply(BigDecimal.valueOf(compoundsPerYear)), MC), MC);
        BigDecimal periods = years.multiply(BigDecimal.valueOf(compoundsPerYear));
        try {
            int wholePeriods = periods.intValueExact();
            if (wholePeriods > 100000) throw new IllegalArgumentException("Compounding period is too large");
            return principal.multiply(base.pow(wholePeriods, MC), MC);
        } catch (ArithmeticException fractionalPeriods) {
            double amount = principal.doubleValue() * StrictMath.pow(base.doubleValue(), periods.doubleValue());
            if (!Double.isFinite(amount)) throw new IllegalArgumentException("Result is outside the supported range");
            return BigDecimal.valueOf(amount);
        }
    }
}
