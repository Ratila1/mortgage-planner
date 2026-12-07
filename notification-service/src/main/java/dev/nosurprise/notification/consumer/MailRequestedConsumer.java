package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.MailRequested;
import dev.nosurprise.notification.config.RabbitConfig;
import dev.nosurprise.notification.service.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Consumer очереди mail.requested (§MICROLOANS.md: notification-service).
 * Отправляет письма через JavaMailSender. Идемпотентность по eventId через Redis.
 */
@Component
public class MailRequestedConsumer {

    private static final Logger log = LoggerFactory.getLogger(MailRequestedConsumer.class);
    static final String IDEMPOTENCY_PREFIX = "mail:requested:";

    private final MailService mailService;
    private final StringRedisTemplate redis;

    public MailRequestedConsumer(MailService mailService, StringRedisTemplate redis) {
        this.mailService = mailService;
        this.redis = redis;
    }

    @RabbitListener(queues = RabbitConfig.MAIL_REQUESTED_Q)
    public void on(dev.nosurprise.common.event.MailRequested event) {
        if (event == null || event.eventId() == null || event.to() == null
                || event.subject() == null || event.body() == null) {
            log.warn("Received invalid MailRequested event: missing required fields");
            throw new IllegalArgumentException("invalid MailRequested event");
        }

        String key = IDEMPOTENCY_PREFIX + event.eventId();
        String done = redis.opsForValue().get(key);
        if ("done".equals(done)) {
            log.info("Mail event {} already processed, skipping", event.eventId());
            return;
        }
        Boolean claimed = redis.opsForValue().setIfAbsent(key, "claimed", Duration.ofMinutes(15));
        if (!Boolean.TRUE.equals(claimed)) {
            log.info("Mail event {} is being processed elsewhere, skipping", event.eventId());
            return;
        }

        try {
            mailService.send(event);
            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process mail event {}", event.eventId(), ex);
            throw ex;
        }
    }
}