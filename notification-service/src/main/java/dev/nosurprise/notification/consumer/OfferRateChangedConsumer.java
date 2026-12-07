package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.OfferRateChanged;
import dev.nosurprise.notification.config.RabbitConfig;
import dev.nosurprise.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Consumer события offer.rate.changed (§MICROLOANS.md: notification-service).
 * Уведомляет пользователей, у которых есть сценарии с этим предложением.
 */
@Component
public class OfferRateChangedConsumer {

    private static final Logger log = LoggerFactory.getLogger(OfferRateChangedConsumer.class);
    static final String IDEMPOTENCY_PREFIX = "offer:rate:changed:";

    private final NotificationService notificationService;
    private final StringRedisTemplate redis;

    public OfferRateChangedConsumer(NotificationService notificationService,
                                    StringRedisTemplate redis) {
        this.notificationService = notificationService;
        this.redis = redis;
    }

    @RabbitListener(queues = RabbitConfig.OFFER_RATE_CHANGED_Q)
    public void on(OfferRateChanged event) {
        if (event == null || event.eventId() == null || event.offerId() == null
                || event.oldRate() == null || event.newRate() == null) {
            log.warn("Received invalid OfferRateChanged event");
            throw new IllegalArgumentException("invalid OfferRateChanged event");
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
            // Бизнес-логика: найти пользователей со сценариями по offerId и создать уведомления.
            // Пока что событие только помечается как обработано, уведомления не создаются
            // (заглушка убрана из продакшен-кода).
            log.info("OfferRateChanged event {} processed: offerId={}, oldRate={}, newRate={} "
                    + "(user notifications not implemented yet)", event.eventId(), event.offerId(),
                    event.oldRate(), event.newRate());
            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process OfferRateChanged event {}", event.eventId(), ex);
            throw ex;
        }
    }
}