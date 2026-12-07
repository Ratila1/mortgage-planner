package dev.nosurprise.mortgage.domain;

import java.math.BigDecimal;

/**
 * Строка графика платежей внутри документа расчёта.
 */
public class ScheduleRowDocument {

    private int month;
    private BigDecimal payment;
    private BigDecimal principal;
    private BigDecimal interest;
    private BigDecimal earlyRepayment;
    private BigDecimal remainingBalance;

    public ScheduleRowDocument() {}

    public ScheduleRowDocument(int month, BigDecimal payment, BigDecimal principal, BigDecimal interest,
                               BigDecimal earlyRepayment, BigDecimal remainingBalance) {
        this.month = month;
        this.payment = payment;
        this.principal = principal;
        this.interest = interest;
        this.earlyRepayment = earlyRepayment;
        this.remainingBalance = remainingBalance;
    }

    // Геттеры/сеттеры
    public int getMonth() { return month; }
    public void setMonth(int month) { this.month = month; }

    public BigDecimal getPayment() { return payment; }
    public void setPayment(BigDecimal payment) { this.payment = payment; }

    public BigDecimal getPrincipal() { return principal; }
    public void setPrincipal(BigDecimal principal) { this.principal = principal; }

    public BigDecimal getInterest() { return interest; }
    public void setInterest(BigDecimal interest) { this.interest = interest; }

    public BigDecimal getEarlyRepayment() { return earlyRepayment; }
    public void setEarlyRepayment(BigDecimal earlyRepayment) { this.earlyRepayment = earlyRepayment; }

    public BigDecimal getRemainingBalance() { return remainingBalance; }
    public void setRemainingBalance(BigDecimal remainingBalance) { this.remainingBalance = remainingBalance; }
}