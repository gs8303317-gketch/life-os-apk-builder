package com.govind.smartcalc.math;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** English-only date presentation for the calculator UI and saved result text. */
public final class DateText {
    private static final DateTimeFormatter DISPLAY =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private DateText() {}

    public static String format(LocalDate date) {
        if (date == null) throw new IllegalArgumentException("Date is required");
        return date.format(DISPLAY);
    }
}
