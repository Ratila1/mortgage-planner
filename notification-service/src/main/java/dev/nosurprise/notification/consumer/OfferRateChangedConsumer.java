package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.OfferRateChanged;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.service.MailService;
import dev.nosurprise.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Consumer события offer.rate.changed (§MICROLOANS.md: notification-service).
 * Уведомляет пользователей, у которых есть сценарии с этим предложением.
 */
@Component
public class OfferRateChangedConsumer {

    private static final Logger log = LoggerFactory.getLogger(OfferRateChangedConsumer.class);
    static final String IDEMPOTENCY_PREFIX = "offer:rate:changed:";

    private final NotificationService notificationService;
    private final MailService mailService;
    private final StringRedisTemplate redis;

    public OfferRateChangedConsumer(NotificationService notificationService,
                                    MailService mailService,
                                    StringRedisTemplate redis) {
        this.notificationService = notificationService;
        this.mailService = mailService;
        this.redis = redis;
    }

    @RabbitListener(queues = "offer.rate.changed.q")
    public void on(OfferRateChanged event) {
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
            // TODO: Найти пользователей, у которых есть сценарии с этим offerId
            // Пока создаём общее уведомление-пример для админа
            Notification notification = new Notification(
                    UUID.fromString("00000000-0000-0000-0000-000000000000"), // system user
                    event.eventId().toString(),
                    "offer.rate.changed",
                    "Изменение ставки банковского предложения",
                    String.format("Ставка предложения %s изменена: %.2f%% -> %.2f%%",
                            event.offerId(), event.oldRate(), event.newRate()),
                    "/admin/offers/" + event.offerId()
            );
            notificationService.createIfAbsent(notification);

            log.info("Created notification for offer rate change: {}", event.offerId());
            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process OfferRateChanged event {}", event.eventId(), ex);
            throw ex;
        }
    }
}