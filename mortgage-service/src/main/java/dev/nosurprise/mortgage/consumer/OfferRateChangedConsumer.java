package dev.nosurprise.mortgage.consumer;

import dev.nosurprise.common.event.OfferRateChanged;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.service.ScenarioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

/**
 * Consumer события offer.rate.changed (§Этап C).
 * Находит расчёты, использующие этот оффер, и пересчитывает их сценарии.
 */
@Component
public class OfferRateChangedConsumer {

    private static final Logger log = LoggerFactory.getLogger(OfferRateChangedConsumer.class);
    static final String IDEMPOTENCY_PREFIX = "offer:rate:changed:";

    private final ScenarioService scenarioService;
    private final CalculationRepository calculationRepository;
    private final StringRedisTemplate redis;

    public OfferRateChangedConsumer(ScenarioService scenarioService,
                                    CalculationRepository calculationRepository,
                                    StringRedisTemplate redis) {
        this.scenarioService = scenarioService;
        this.calculationRepository = calculationRepository;
        this.redis = redis;
    }

    @RabbitListener(queues = "offer.rate.changed.q")
    public void on(dev.nosurprise.common.event.OfferRateChanged event) {
        if (event == null || event.eventId() == null) {
            log.warn("Received invalid OfferRateChanged event");
            return;
        }

        String key = IDEMPOTENCY_PREFIX + event.eventId();
        String done = redis.opsForValue().get(key);
        if ("done".equals(done)) {
            log.info("OfferRateChanged event {} already processed, skipping", event.eventId());
            return;
        }
        Boolean claimed = redis.opsForValue().setIfAbsent(key, "claimed", Duration.ofMinutes(15));
        if (!Boolean.TRUE.equals(claimed)) {
            log.info("OfferRateChanged event {} is being processed elsewhere, skipping", event.eventId());
            return;
        }

        try {
            log.info("Processing OfferRateChanged for offer {}: {} -> {}", event.offerId(), event.oldRate(), event.newRate());

            // Найти все расчёты, использующие этот оффер
            List<CalculationDocument> calculations = calculationRepository.findByOfferId(event.offerId().toString());
            log.info("Found {} calculations for offer {}", calculations.size(), event.offerId());

            for (CalculationDocument calc : calculations) {
                // Пересчитать все сценарии этого расчёта
                scenarioService.recalculateForOfferRateChange(calc.getCalcId(), event.oldRate(), event.newRate());
            }

            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process OfferRateChanged event {}", event.eventId(), ex);
            throw ex;
        }
    }
}