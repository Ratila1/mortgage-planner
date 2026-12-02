package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/**
 * Ответ оффера в контракте фронтенда (BankOffer).
 * id — бизнес-идентификатор оффера; деньги и проценты — строками.
 */
public record OfferResponse(
        String id,
        String bankName,
        String rate,
        String minDownPaymentPercent,
        Integer maxTermMonths,
        boolean active,
        String updatedAt
) {}
