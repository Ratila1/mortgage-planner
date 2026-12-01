package dev.nosurprise.mortgage.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Банковское предложение (оффер) в MongoDB (§Этап C: коллекция offers).
 */
@Document(collection = "offers")
public class OfferDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String offerId;

    private String bankName;
    private String productName;

    private BigDecimal baseRate;
    private BigDecimal margin;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    private Integer minYears;
    private Integer maxYears;

    private boolean active;
    private boolean special;

    private Instant createdAt;
    private Instant updatedAt;

    // Конструкторы
    public OfferDocument() {}

    public OfferDocument(String offerId, String bankName, String productName, BigDecimal baseRate,
                         BigDecimal margin, BigDecimal minAmount, BigDecimal maxAmount,
                         Integer minYears, Integer maxYears, boolean active, boolean special) {
        this.offerId = offerId;
        this.bankName = bankName;
        this.productName = productName;
        this.baseRate = baseRate;
        this.margin = margin;
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.minYears = minYears;
        this.maxYears = maxYears;
        this.active = active;
        this.special = special;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    // Геттеры/сеттеры
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getOfferId() { return offerId; }
    public void setOfferId(String offerId) { this.offerId = offerId; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public BigDecimal getBaseRate() { return baseRate; }
    public void setBaseRate(BigDecimal baseRate) { this.baseRate = baseRate; }

    public BigDecimal getMargin() { return margin; }
    public void setMargin(BigDecimal margin) { this.margin = margin; }

    public BigDecimal getMinAmount() { return minAmount; }
    public void setMinAmount(BigDecimal minAmount) { this.minAmount = minAmount; }

    public BigDecimal getMaxAmount() { return maxAmount; }
    public void setMaxAmount(BigDecimal maxAmount) { this.maxAmount = maxAmount; }

    public Integer getMinYears() { return minYears; }
    public void setMinYears(Integer minYears) { this.minYears = minYears; }

    public Integer getMaxYears() { return maxYears; }
    public void setMaxYears(Integer maxYears) { this.maxYears = maxYears; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean isSpecial() { return special; }
    public void setSpecial(boolean special) { this.special = special; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}