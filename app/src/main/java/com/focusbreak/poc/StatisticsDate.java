package com.focusbreak.poc;

import java.time.LocalDate;

final class StatisticsDate {
    static final LocalDate MIN_DAY = LocalDate.of(1900, 1, 1);
    private LocalDate fixedDay;

    StatisticsDate(String savedDay) {
        fixedDay = savedDay == null ? null : LocalDate.parse(savedDay);
    }

    LocalDate day(LocalDate today) {
        if (fixedDay != null && !fixedDay.isBefore(today)) {
            fixedDay = null;
        }
        return fixedDay == null ? today : fixedDay;
    }

    void select(LocalDate date, LocalDate today) {
        LocalDate bounded = date.isBefore(MIN_DAY) ? MIN_DAY : date;
        fixedDay = bounded.isBefore(today) ? bounded : null;
    }

    void move(int days, LocalDate today) {
        select(day(today).plusDays(days), today);
    }

    String savedDay() {
        return fixedDay == null ? null : fixedDay.toString();
    }
}
