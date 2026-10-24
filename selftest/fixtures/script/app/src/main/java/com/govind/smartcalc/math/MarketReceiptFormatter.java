package com.govind.smartcalc.math;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public final class MarketReceiptFormatter {
    private MarketReceiptFormatter() {}

    public static final class Line {
        public final String name;
        public final String calculation;
        public final BigDecimal price;

        public Line(String name,String calculation,BigDecimal price) {
            this.name=clean(name);
            this.calculation=clean(calculation);
            this.price=price;
        }
    }

    public static String format(List<Line> lines,BigDecimal exact,String roundingMode,BigDecimal payable,BigDecimal paid) {
        if(lines==null||lines.isEmpty())throw new IllegalArgumentException("Add at least one item first");
        if(exact==null||payable==null)throw new IllegalArgumentException("Shopping total is unavailable");
        StringBuilder out=new StringBuilder("GOVIND SMART CALCULATOR\nMARKET SHOPPING LIST\n\n");
        for(int i=0;i<lines.size();i++){
            Line line=lines.get(i);
            if(line==null||line.price==null)throw new IllegalArgumentException("A shopping item is incomplete");
            out.append(i+1).append(". ").append(line.name.isEmpty()?"Item "+(i+1):line.name).append('\n');
            out.append("   ").append(line.calculation).append('\n');
            out.append("   Item total: ₹").append(Numbers.money(line.price)).append("\n\n");
        }
        out.append("--------------------------------\n");
        out.append("Exact total: ₹").append(Numbers.money(exact)).append('\n');
        BigDecimal adjustment=payable.subtract(exact).setScale(2,RoundingMode.HALF_UP);
        if(adjustment.signum()!=0){
            out.append("Cash rounding: ").append(clean(roundingMode)).append(" (").append(adjustment.signum()>0?"+₹":"-₹").append(Numbers.money(adjustment.abs())).append(")\n");
        }
        out.append("PAYABLE: ₹").append(Numbers.money(payable));
        if(paid!=null){
            BigDecimal normalizedPaid=paid.setScale(2,RoundingMode.HALF_UP);
            BigDecimal balance=normalizedPaid.subtract(payable).setScale(2,RoundingMode.HALF_UP);
            out.append("\nPaid: ₹").append(Numbers.money(normalizedPaid));
            out.append(balance.signum()>=0?"\nChange: ₹":"\nRemaining: ₹").append(Numbers.money(balance.abs()));
        }
        out.append("\n\nCalculated offline • No ads");
        return out.toString();
    }

    private static String clean(String value) {
        if(value==null)return "";
        return value.replace('\n',' ').replace('\r',' ').trim().replaceAll("\\s+"," ");
    }
}
