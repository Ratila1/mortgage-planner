package dev.nosurprise.mortgage.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Документ сценария ипотеки в MongoDB (§Этап C: коллекция scenarios).
 * Сценарий привязан к расчёту (calcId) и принадлежит пользователю (userId).
 */
@Document(collection = "scenarios")
public class ScenarioDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String scenarioId;

    @Indexed
    private String calcId;

    @Indexed
    private String userId;

    private String name;
    private String description;

    // Переопределённые параметры (если null — берутся из расчёта)
    private BigDecimal amount;
    private BigDecimal annualRate;
    private Integer years;
    private String paymentType;

    // Результаты пересчёта (кэш)
    private BigDecimal monthlyPayment;
    private BigDecimal totalPayment;
    private BigDecimal totalInterest;
    private BigDecimal totalOverpayment;

    private Instant createdAt;
    private Instant updatedAt;

    // Конструкторы
    public ScenarioDocument() {}

    public ScenarioDocument(String scenarioId, String calcId, String userId, String name) {
        this.scenarioId = scenarioId;
        this.calcId = calcId;
        this.userId = userId;
        this.name = name;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    // Геттеры/сеттеры
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getScenarioId() { return scenarioId; }
    public void setScenarioId(String scenarioId) { this.scenarioId = scenarioId; }

    public String getCalcId() { return calcId; }
    public void setCalcId(String calcId) { this.calcId = calcId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public BigDecimal getAnnualRate() { return annualRate; }
    public void setAnnualRate(BigDecimal annualRate) { this.annualRate = annualRate; }

    public Integer getYears() { return years; }
    public void setYears(Integer years) { this.years = years; }

    public String getPaymentType() { return paymentType; }
    public void setPaymentType(String paymentType) { this.paymentType = paymentType; }

    public BigDecimal getMonthlyPayment() { return monthlyPayment; }
    public void setMonthlyPayment(BigDecimal monthlyPayment) { this.monthlyPayment = monthlyPayment; }

    public BigDecimal getTotalPayment() { return totalPayment; }
    public void setTotalPayment(BigDecimal totalPayment) { this.totalPayment = totalPayment; }

    public BigDecimal getTotalInterest() { return totalInterest; }
    public void setTotalInterest(BigDecimal totalInterest) { this.totalInterest = totalInterest; }

    public BigDecimal getTotalOverpayment() { return totalOverpayment; }
    public void setTotalOverpayment(BigDecimal totalOverpayment) { this.totalOverpayment = totalOverpayment; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}