package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.domain.OfferDocument;
import dev.nosurprise.mortgage.domain.OutboxEvent;
import dev.nosurprise.mortgage.repository.OfferRepository;
import dev.nosurprise.mortgage.web.dto.CreateOfferRequest;
import dev.nosurprise.mortgage.web.dto.UpdateOfferRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Сервис банковских предложений (§Этап C).
 * Админские операции — внутри сервиса, нет отдельного admin-сервиса.
 */
@Service
public class OfferService {

    private final OfferRepository repository;
    private final ScenarioService scenarioService;
    private final OutboxService outboxService;

    public OfferService(OfferRepository repository, ScenarioService scenarioService, OutboxService outboxService) {
        this.repository = repository;
        this.scenarioService = scenarioService;
        this.outboxService = outboxService;
    }

    /**
     * Публикует событие изменения ставки оффера в outbox.
     */
    public void publishOfferRateChanged(String offerId, BigDecimal oldRate, BigDecimal newRate) {
        outboxService.save(new OutboxEvent(
                UUID.randomUUID().toString(),
                "offer.rate.changed",
                buildOfferRateChangedPayload(offerId, oldRate, newRate),
                1,
                Instant.now()
        ));
    }

    private String buildOfferRateChangedPayload(String offerId, BigDecimal oldRate, BigDecimal newRate) {
        return """
                {"eventId":"%s","occurredAt":"%s","schemaVersion":1,"offerId":"%s","oldRate":%s,"newRate":%s}
                """.formatted(UUID.randomUUID(), Instant.now(), offerId, oldRate, newRate);
    }

    /** Список активных офферов (публичный). */
    public List<OfferDocument> getActiveOffers() {
        return repository.findByActiveTrue();
    }

    /** Админ: список всех офферов (фронтенд ждёт плоский массив). */
    public List<OfferDocument> getAllOffers() {
        return repository.findAll();
    }

    /** Админ: создание оффера. */
    @Transactional
    public OfferDocument create(CreateOfferRequest request) {
        String offerId = UUID.randomUUID().toString();
        OfferDocument offer = new OfferDocument(
                offerId, request.bankName(), request.rate(),
                request.minDownPaymentPercent(), request.maxTermMonths(), request.active()
        );
        return repository.save(offer);
    }

    /** Админ: обновление оффера. */
    @Transactional
    public OfferDocument update(String offerId, UpdateOfferRequest request) {
        OfferDocument offer = repository.findByOfferId(offerId)
                .orElseThrow(() -> new OfferNotFoundException("offer not found: " + offerId));

        BigDecimal oldRate = offer.getRate();

        if (request.bankName() != null) offer.setBankName(request.bankName());
        if (request.rate() != null) offer.setRate(request.rate());
        if (request.minDownPaymentPercent() != null) offer.setMinDownPaymentPercent(request.minDownPaymentPercent());
        if (request.maxTermMonths() != null) offer.setMaxTermMonths(request.maxTermMonths());
        if (request.active() != null) offer.setActive(request.active());

        offer.setUpdatedAt(Instant.now());
        OfferDocument saved = repository.save(offer);

        BigDecimal newRate = saved.getRate();
        if (oldRate != null && newRate != null && oldRate.compareTo(newRate) != 0) {
            // Публикуем событие изменения ставки в outbox
            publishOfferRateChanged(saved.getOfferId(), oldRate, newRate);
        }
        return saved;
    }

    /** Админ: удаление оффера. */
    @Transactional
    public void delete(String offerId) {
        repository.findByOfferId(offerId).ifPresent(repository::delete);
    }
}
