package com.govind.smartcalc.math;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;

public final class DateMath {
    private DateMath() {}

    public static Period age(LocalDate birthDate, LocalDate onDate) {
        if (birthDate.isAfter(onDate)) throw new IllegalArgumentException("Birth date cannot be after calculation date");
        return Period.between(birthDate, onDate);
    }

    public static long daysBetween(LocalDate first, LocalDate second) { return Math.abs(ChronoUnit.DAYS.between(first, second)); }

    public static long workingDays(LocalDate first, LocalDate second) {
        LocalDate start = first.isBefore(second) ? first : second;
        LocalDate end = first.isBefore(second) ? second : first;
        long calendarDays = ChronoUnit.DAYS.between(start, end);
        long days = (calendarDays / 7) * 5;
        long remainder = calendarDays % 7;
        for (long i = 0; i < remainder; i++) {
            LocalDate date = start.plusDays(i);
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) days++;
        }
        return days;
    }

    public static LocalDate nextBirthday(LocalDate birthDate, LocalDate today) {
        int day = birthDate.getDayOfMonth();
        int month = birthDate.getMonthValue();
        LocalDate candidate;
        try { candidate = LocalDate.of(today.getYear(), month, day); }
        catch (Exception leap) { candidate = LocalDate.of(today.getYear(), 2, 28); }
        if (candidate.isBefore(today)) {
            try { candidate = LocalDate.of(today.getYear() + 1, month, day); }
            catch (Exception leap) { candidate = LocalDate.of(today.getYear() + 1, 2, 28); }
        }
        return candidate;
    }
}
