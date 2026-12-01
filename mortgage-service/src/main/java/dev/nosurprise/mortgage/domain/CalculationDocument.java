package dev.nosurprise.mortgage.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Документ расчёта ипотеки в MongoDB (§Этап C: коллекция calculations).
 */
@Document(collection = "calculations")
public class CalculationDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String calcId;

    @Indexed
    private String offerId;

    private String userId;

    private BigDecimal amount;
    private BigDecimal annualRate;
    private int years;
    private String paymentType;

    private BigDecimal monthlyPayment;
    private BigDecimal totalPayment;
    private BigDecimal totalInterest;
    private BigDecimal totalPrincipal;
    private BigDecimal totalEarlyRepayment;

    private List<ScheduleRowDocument> schedule;

    private Instant createdAt;
    private Instant updatedAt;

    // Конструкторы
    public CalculationDocument() {}

    public CalculationDocument(String calcId, String userId, BigDecimal amount, BigDecimal annualRate,
                               int years, String paymentType, BigDecimal monthlyPayment,
                               BigDecimal totalPayment, BigDecimal totalInterest, BigDecimal totalPrincipal,
                               BigDecimal totalEarlyRepayment, List<ScheduleRowDocument> schedule) {
        this.calcId = calcId;
        this.userId = userId;
        this.amount = amount;
        this.annualRate = annualRate;
        this.years = years;
        this.paymentType = paymentType;
        this.monthlyPayment = monthlyPayment;
        this.totalPayment = totalPayment;
        this.totalInterest = totalInterest;
        this.totalPrincipal = totalPrincipal;
        this.totalEarlyRepayment = totalEarlyRepayment;
        this.schedule = schedule;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public CalculationDocument(String calcId, String offerId, String userId, BigDecimal amount, BigDecimal annualRate,
                               int years, String paymentType, BigDecimal monthlyPayment,
                               BigDecimal totalPayment, BigDecimal totalInterest, BigDecimal totalPrincipal,
                               BigDecimal totalEarlyRepayment, List<ScheduleRowDocument> schedule) {
        this.calcId = calcId;
        this.offerId = offerId;
        this.userId = userId;
        this.amount = amount;
        this.annualRate = annualRate;
        this.years = years;
        this.paymentType = paymentType;
        this.monthlyPayment = monthlyPayment;
        this.totalPayment = totalPayment;
        this.totalInterest = totalInterest;
        this.totalPrincipal = totalPrincipal;
        this.totalEarlyRepayment = totalEarlyRepayment;
        this.schedule = schedule;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    // Геттеры/сеттеры
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCalcId() { return calcId; }
    public void setCalcId(String calcId) { this.calcId = calcId; }

    public String getOfferId() { return offerId; }
    public void setOfferId(String offerId) { this.offerId = offerId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public BigDecimal getAnnualRate() { return annualRate; }
    public void setAnnualRate(BigDecimal annualRate) { this.annualRate = annualRate; }

    public int getYears() { return years; }
    public void setYears(int years) { this.years = years; }

    public String getPaymentType() { return paymentType; }
    public void setPaymentType(String paymentType) { this.paymentType = paymentType; }

    public BigDecimal getMonthlyPayment() { return monthlyPayment; }
    public void setMonthlyPayment(BigDecimal monthlyPayment) { this.monthlyPayment = monthlyPayment; }

    public BigDecimal getTotalPayment() { return totalPayment; }
    public void setTotalPayment(BigDecimal totalPayment) { this.totalPayment = totalPayment; }

    public BigDecimal getTotalInterest() { return totalInterest; }
    public void setTotalInterest(BigDecimal totalInterest) { this.totalInterest = totalInterest; }

    public BigDecimal getTotalPrincipal() { return totalPrincipal; }
    public void setTotalPrincipal(BigDecimal totalPrincipal) { this.totalPrincipal = totalPrincipal; }

    public BigDecimal getTotalEarlyRepayment() { return totalEarlyRepayment; }
    public void setTotalEarlyRepayment(BigDecimal totalEarlyRepayment) { this.totalEarlyRepayment = totalEarlyRepayment; }

    public List<ScheduleRowDocument> getSchedule() { return schedule; }
    public void setSchedule(List<ScheduleRowDocument> schedule) { this.schedule = schedule; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}