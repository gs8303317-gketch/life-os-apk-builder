package com.govind.smartcalc.math;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class StatisticsMath {
    public static final int MAX_INPUT_CHARS = 8000;
    public static final int MAX_VALUES = 1000;

    private StatisticsMath() {}

    public static final class Summary {
        public final int count;
        public final BigDecimal sum;
        public final BigDecimal average;
        public final BigDecimal minimum;
        public final BigDecimal maximum;

        private Summary(int count,BigDecimal sum,BigDecimal average,BigDecimal minimum,BigDecimal maximum) {
            this.count=count;this.sum=sum;this.average=average;this.minimum=minimum;this.maximum=maximum;
        }
    }

    public static Summary summarize(String raw) {
        if(raw==null||raw.trim().isEmpty())throw new IllegalArgumentException("Enter at least one value");
        if(raw.length()>MAX_INPUT_CHARS)throw new IllegalArgumentException("Value list supports up to "+MAX_INPUT_CHARS+" characters");
        String[] tokens=raw.trim().split("[,;\\s]+");
        if(tokens.length>MAX_VALUES)throw new IllegalArgumentException("Use at most "+MAX_VALUES+" values at once");
        int count=0;BigDecimal sum=BigDecimal.ZERO,minimum=null,maximum=null;
        for(String token:tokens){
            if(token.isEmpty())continue;
            BigDecimal value=Numbers.parseDecimal(token,"Value");
            sum=sum.add(value);minimum=minimum==null||value.compareTo(minimum)<0?value:minimum;maximum=maximum==null||value.compareTo(maximum)>0?value:maximum;count++;
        }
        if(count==0)throw new IllegalArgumentException("Enter at least one value");
        BigDecimal average=sum.divide(BigDecimal.valueOf(count),16,RoundingMode.HALF_UP);
        return new Summary(count,sum,average,minimum,maximum);
    }
}
