package com.gabriel.assistentefinanceiro.service;

import java.math.BigDecimal;
import java.time.*;

public final class Schedule {
    private Schedule() {}

    public static BigDecimal part(BigDecimal total, int count, int index) {
        var cents = total.movePointRight(2).toBigIntegerExact();
        var qr = cents.divideAndRemainder(java.math.BigInteger.valueOf(count));
        return new BigDecimal(qr[0],2).add(index < qr[1].intValueExact() ? new BigDecimal("0.01") : BigDecimal.ZERO);
    }

    public static LocalDate day(YearMonth month,int day) {
        return month.atDay(Math.min(day,month.lengthOfMonth()));
    }

    public static LocalDate firstDue(LocalDate purchase,int close,int due) {
        YearMonth cycle=YearMonth.from(purchase);
        if (!purchase.isBefore(day(cycle,close))) cycle=cycle.plusMonths(1);
        if (!day(cycle,due).isAfter(day(cycle,close))) cycle=cycle.plusMonths(1);
        return day(cycle,due);
    }
}
