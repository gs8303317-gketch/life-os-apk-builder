package com.govind.smartcalc.math;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.Arrays;
import java.util.Locale;

public final class CalculatorMathTest {
    private static int assertions;

    public static void main(String[] args) {
        expressionTests();
        marketTests();
        financeTests();
        receiptTests();
        statisticsTests();
        dateTests();
        conversionTests();
        validationTests();
        System.out.println("PASS: " + assertions + " calculation assertions");
    }

    private static void expressionTests() {
        ExpressionEngine engine = new ExpressionEngine();
        close(14, engine.evaluate("2+3*4"));
        close(512, engine.evaluate("2^3^2"));
        close(-4, engine.evaluate("-2^2"));
        close(1, engine.evaluate("sin(90)"));
        close(6, engine.evaluate("3!"));
        close(.25, engine.evaluate("25%"));
        close(5, engine.evaluate("sqrt(9)+log(100)"));
        close(14, engine.evaluate("((2+3)*4^2-10)/5"));
        close(.125, engine.evaluate("2^-3"));
        close(9, engine.evaluate("abs(-5)+sqrt(16)"));
        equals("0.3", Numbers.format(engine.evaluate("0.1+0.2"), 8));
    }

    private static void marketTests() {
        equals("per kg", MarketMath.RATE_UNITS[0]);
        equals("per dozen", MarketMath.RATE_UNITS[8]);
        equals("per gram", MarketMath.RATE_UNITS[9]);
        equals("aadha kg (500 g)", MarketMath.QUANTITY_UNITS[3]);
        equals("pauna kg (750 g)", MarketMath.QUANTITY_UNITS[4]);
        equals("sawa kg (1250 g)", MarketMath.QUANTITY_UNITS[5]);
        equals("dedh kg (1500 g)", MarketMath.QUANTITY_UNITS[6]);
        equals("paune 2 kg (1750 g)", MarketMath.QUANTITY_UNITS[7]);
        equals("dhai kg (2500 g)", MarketMath.QUANTITY_UNITS[8]);
        decimal("500", MarketMath.priceDecimal(new BigDecimal("2"), "per gram", new BigDecimal("250"), "g"));
        decimal("250", MarketMath.quantityForBudgetDecimal(new BigDecimal("2"), "per gram", new BigDecimal("500")));
        close(15, MarketMath.price(40, "per kg", 375, "g"));
        close(20, MarketMath.price(40, "per kg", 2, "paav (250 g)"));
        close(60, MarketMath.price(120, "per litre", 500, "ml"));
        close(30, MarketMath.price(60, "per dozen", 6, "piece"));
        close(750, MarketMath.quantityForBudget(40, "per kg", 30));
        equals("750 g", MarketMath.reverseQuantityLabel(750, "per kg"));
        decimal("30", MarketMath.priceDecimal(new BigDecimal("40"), "per kg", new BigDecimal("3"), "paav (250 g)"));
        decimal("20", MarketMath.priceDecimal(new BigDecimal("40"), "per kg", BigDecimal.ONE, "aadha kg (500 g)"));
        decimal("30", MarketMath.priceDecimal(new BigDecimal("40"), "per kg", BigDecimal.ONE, "pauna kg (750 g)"));
        decimal("62.5", MarketMath.priceDecimal(new BigDecimal("50"), "per kg", BigDecimal.ONE, "sawa kg (1250 g)"));
        decimal("60", MarketMath.priceDecimal(new BigDecimal("40"), "per kg", BigDecimal.ONE, "dedh kg (1500 g)"));
        decimal("70", MarketMath.priceDecimal(new BigDecimal("40"), "per kg", BigDecimal.ONE, "paune 2 kg (1750 g)"));
        decimal("100", MarketMath.priceDecimal(new BigDecimal("40"), "per kg", BigDecimal.ONE, "dhai kg (2500 g)"));
        decimal("750", MarketMath.quantityForBudgetDecimal(new BigDecimal("40"), "per kg", new BigDecimal("30")));
        decimal("104.20", MarketMath.payable(new BigDecimal("104.20"), "Exact paise"));
        decimal("104.00", MarketMath.payable(new BigDecimal("104.20"), "Nearest ₹1"));
        decimal("105.00", MarketMath.payable(new BigDecimal("104.50"), "Nearest ₹1"));
        decimal("104.50", MarketMath.payable(new BigDecimal("104.30"), "Nearest ₹0.50"));
    }

    private static void financeTests() {
        close(25, FinanceMath.percentOf(10, 250));
        close(20, FinanceMath.whatPercent(50, 250));
        close(25, FinanceMath.percentChange(80, 100));
        close(1000, FinanceMath.emi(12000, 0, 12));
        close(1000, FinanceMath.simpleInterest(10000, 10, 1));
        close(12100, FinanceMath.compoundAmount(10000, 10, 2, 1));
        decimal("25", FinanceMath.percentOf(new BigDecimal("10"), new BigDecimal("250")));
        decimal("1000", FinanceMath.emi(new BigDecimal("12000"), BigDecimal.ZERO, 12));
        decimal("1000", FinanceMath.simpleInterest(new BigDecimal("10000"), new BigDecimal("10"), BigDecimal.ONE));
        decimal("12100", FinanceMath.compoundAmount(new BigDecimal("10000"), new BigDecimal("10"), new BigDecimal("2"), 1));
        equals("8884.88", Numbers.money(FinanceMath.emi(new BigDecimal("100000"), new BigDecimal("12"), 12)));
        BigDecimal largeLoanEmi=FinanceMath.emi(new BigDecimal("20000000"),new BigDecimal("8.75"),180);
        equals("199889.73",Numbers.money(largeLoanEmi));
        equals("35980151.40",Numbers.money(largeLoanEmi.setScale(2,java.math.RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(180))));
    }

    private static void receiptTests() {
        MarketReceiptFormatter.Line onion=new MarketReceiptFormatter.Line("Pyaaz","₹40 per kg × 3 paav (250 g)",new BigDecimal("30.00"));
        String receipt=MarketReceiptFormatter.format(Arrays.asList(onion),new BigDecimal("30.00"),"Exact paise",new BigDecimal("30.00"),new BigDecimal("50"));
        contains(receipt,"MARKET SHOPPING LIST");
        contains(receipt,"1. Pyaaz\n   ₹40 per kg × 3 paav (250 g)");
        contains(receipt,"PAYABLE: ₹30.00");
        contains(receipt,"Change: ₹20.00");
        String rounded=MarketReceiptFormatter.format(Arrays.asList(new MarketReceiptFormatter.Line("Sabzi\nFresh","₹104.20 per item",new BigDecimal("104.20"))),new BigDecimal("104.20"),"Nearest ₹1",new BigDecimal("104.00"),null);
        contains(rounded,"Sabzi Fresh");
        contains(rounded,"Nearest ₹1 (-₹0.20)");
    }

    private static void statisticsTests() {
        StatisticsMath.Summary summary=StatisticsMath.summarize("1, 2; 3.5 -1.5");
        equals(4,summary.count);decimal("5.0",summary.sum);decimal("1.25",summary.average);decimal("-1.5",summary.minimum);decimal("3.5",summary.maximum);
        StringBuilder thousand=new StringBuilder();for(int i=0;i<StatisticsMath.MAX_VALUES;i++){if(i>0)thousand.append(',');thousand.append('1');}
        StatisticsMath.Summary limit=StatisticsMath.summarize(thousand.toString());equals(StatisticsMath.MAX_VALUES,limit.count);decimal("1000",limit.sum);
        StringBuilder tooMany=new StringBuilder(thousand);tooMany.append(",1");throwsError(()->StatisticsMath.summarize(tooMany.toString()));
        StringBuilder tooLong=new StringBuilder();for(int i=0;i<=StatisticsMath.MAX_INPUT_CHARS;i++)tooLong.append('1');throwsError(()->StatisticsMath.summarize(tooLong.toString()));
    }

    private static void dateTests() {
        Period age = DateMath.age(LocalDate.of(2000, 1, 15), LocalDate.of(2026, 8, 2));
        equals(26, age.getYears()); equals(6, age.getMonths()); equals(18, age.getDays());
        equals(10L, DateMath.daysBetween(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 11)));
        equals(7L, DateMath.workingDays(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 11)));
        equals(LocalDate.of(2025, 2, 28), DateMath.nextBirthday(LocalDate.of(2000, 2, 29), LocalDate.of(2024, 3, 1)));
        equals(LocalDate.of(2026, 8, 2), DateMath.nextBirthday(LocalDate.of(2000, 8, 2), LocalDate.of(2026, 8, 2)));
        Period leapAge = DateMath.age(LocalDate.of(2004, 2, 29), LocalDate.of(2024, 2, 29));
        equals(20, leapAge.getYears()); equals(0, leapAge.getMonths()); equals(0, leapAge.getDays());
        equals(2L, DateMath.daysBetween(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1)));
        equals(1L, DateMath.daysBetween(LocalDate.of(2023, 2, 28), LocalDate.of(2023, 3, 1)));
        equals(5L, DateMath.workingDays(LocalDate.of(2026, 8, 3), LocalDate.of(2026, 8, 10)));
        equals(5L, DateMath.workingDays(LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 3)));
        equals(52179L, DateMath.workingDays(LocalDate.of(1900, 1, 1), LocalDate.of(2100, 1, 1)));
        Locale previous=Locale.getDefault();
        try {
            Locale.setDefault(new Locale("hi","IN"));
            equals("04 Jun 2001",DateText.format(LocalDate.of(2001,6,4)));
            equals("02 Aug 2026",DateText.format(LocalDate.of(2026,8,2)));
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static void conversionTests() {
        if (!Arrays.asList(ConversionEngine.categories()).contains("Temperature")) fail("Temperature category missing");
        assertions++;
        close(1000, ConversionEngine.convert("Weight", "Kilogram", "Gram", 1));
        close(32, ConversionEngine.convert("Temperature", "Celsius", "Fahrenheit", 0));
        close(273.15, ConversionEngine.convert("Temperature", "Celsius", "Kelvin", 0));
        close(1024, ConversionEngine.convert("Data", "Kilobyte", "Byte", 1));
    }

    private static void validationTests() {
        throwsError(() -> new ExpressionEngine().evaluate("1/0"));
        throwsError(() -> MarketMath.price(40, "per kg", 1, "litre"));
        throwsError(() -> FinanceMath.emi(0, 10, 12));
        throwsError(() -> DateMath.age(LocalDate.now(), LocalDate.now().minusDays(1)));
        throwsError(() -> new ExpressionEngine().evaluate("(2+3"));
        throwsError(() -> new ExpressionEngine().evaluate("45.6.7"));
        throwsError(() -> new ExpressionEngine().evaluate("2+)"));
        throwsError(() -> MarketMath.priceDecimal(BigDecimal.ONE, "per litre", BigDecimal.ONE, "kg"));
        throwsError(() -> Numbers.parseDecimal("1E1000", "Value"));
        throwsError(() -> Numbers.parseDecimal("45.6.7", "Value"));
    }

    private static void close(double expected, double actual) { if (Math.abs(expected - actual) > 1e-6) fail("Expected " + expected + " but got " + actual); assertions++; }
    private static void equals(Object expected, Object actual) { if (!expected.equals(actual)) fail("Expected " + expected + " but got " + actual); assertions++; }
    private static void decimal(String expected, BigDecimal actual) { if (new BigDecimal(expected).compareTo(actual) != 0) fail("Expected " + expected + " but got " + actual); assertions++; }
    private static void contains(String actual,String expected) { if(!actual.contains(expected))fail("Expected text to contain: " + expected + "\nActual: " + actual); assertions++; }
    private static void throwsError(Runnable action) { try { action.run(); fail("Expected an error"); } catch (IllegalArgumentException expected) { assertions++; } }
    private static void fail(String message) { throw new AssertionError(message); }
}
