package dev.nosurprise.mortgage.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Банковское предложение (оффер) в MongoDB (§6.1: коллекция offers).
 * Контракт совпадает с фронтендом (BankOffer): rate, minDownPaymentPercent, maxTermMonths.
 */
@Document(collection = "offers")
public class OfferDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String offerId;

    private String bankName;

    /** Ставка, % годовых. */
    private BigDecimal rate;
    /** Минимальный первоначальный взнос, % от цены. */
    private BigDecimal minDownPaymentPercent;
    /** Максимальный срок кредита в месяцах. */
    private Integer maxTermMonths;

    private boolean active;

    private Instant createdAt;
    private Instant updatedAt;

    // Конструкторы
    public OfferDocument() {}

    public OfferDocument(String offerId, String bankName, BigDecimal rate,
                         BigDecimal minDownPaymentPercent, Integer maxTermMonths, boolean active) {
        this.offerId = offerId;
        this.bankName = bankName;
        this.rate = rate;
        this.minDownPaymentPercent = minDownPaymentPercent;
        this.maxTermMonths = maxTermMonths;
        this.active = active;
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

    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }

    public BigDecimal getMinDownPaymentPercent() { return minDownPaymentPercent; }
    public void setMinDownPaymentPercent(BigDecimal minDownPaymentPercent) {
        this.minDownPaymentPercent = minDownPaymentPercent;
    }

    public Integer getMaxTermMonths() { return maxTermMonths; }
    public void setMaxTermMonths(Integer maxTermMonths) { this.maxTermMonths = maxTermMonths; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
