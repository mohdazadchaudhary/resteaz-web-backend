package com.restaurant.backend.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/**
 * Inclusive calendar-month period used by attendance and payroll.
 */
public record MonthPeriod(String label, LocalDate from, LocalDate to) {

    public static MonthPeriod parse(String month) {
        try {
            YearMonth yearMonth = month == null || month.isBlank()
                    ? YearMonth.now()
                    : YearMonth.parse(month.trim());
            return new MonthPeriod(yearMonth.toString(), yearMonth.atDay(1), yearMonth.atEndOfMonth());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Month must use the YYYY-MM format");
        }
    }
}
