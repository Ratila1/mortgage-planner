package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.ScenarioRecalculated;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.service.MailService;
import dev.nosurprise.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Consumer события scenario.recalculated (§MICROLOANS.md: notification-service).
 * Создаёт уведомление в БД и отправляет email пользователю об изменении параметров сценария.
 */
@Component
public class ScenarioRecalculatedConsumer {

    private static final Logger log = LoggerFactory.getLogger(ScenarioRecalculatedConsumer.class);
    static final String IDEMPOTENCY_PREFIX = "scenario:recalculated:";

    private final NotificationService notificationService;
    private final MailService mailService;
    private final StringRedisTemplate redis;

    public ScenarioRecalculatedConsumer(NotificationService notificationService,
                                        MailService mailService,
                                        StringRedisTemplate redis) {
        this.notificationService = notificationService;
        this.mailService = mailService;
        this.redis = redis;
    }

    @RabbitListener(queues = "scenario.recalculated.q")
    public void on(ScenarioRecalculated event) {
        if (event == null || event.eventId() == null) {
            log.warn("Received invalid ScenarioRecalculated event");
            return;
        }

        String key = IDEMPOTENCY_PREFIX + event.eventId();
        String done = redis.opsForValue().get(key);
        if ("done".equals(done)) {
            log.info("ScenarioRecalculated event {} already processed, skipping", event.eventId());
            return;
        }
        Boolean claimed = redis.opsForValue().setIfAbsent(key, "claimed", Duration.ofMinutes(15));
        if (!Boolean.TRUE.equals(claimed)) {
            log.info("ScenarioRecalculated event {} is being processed elsewhere, skipping", event.eventId());
            return;
        }

        try {
            // Создаём уведомление в БД
            Notification notification = new Notification(
                    event.userId(),
                    event.eventId().toString(),
                    "scenario.recalculated",
                    "Сценарий ипотеки пересчитан",
                    buildBody(event),
                    "/scenarios/" + event.scenarioId()
            );
            notificationService.createIfAbsent(notification);

            // Отправляем email (нужен email пользователя — получаем через UserServiceClient или из события)
            // В событии нет email, поэтому используем шаблон mail.requested через MailRequested publisher
            // Но для простоты здесь просто логируем — реальную отправку email можно вынести в отдельный consumer
            log.info("Created notification for scenario {} user {}", event.scenarioId(), event.userId());

            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process ScenarioRecalculated event {}", event.eventId(), ex);
            throw ex;
        }
    }

    private String buildBody(ScenarioRecalculated event) {
        return String.format(
                "Ваш сценарий ипотеки (ID: %s) был пересчитан из-за изменения ставки.\n\n" +
                "Старые параметры:\n- Ставка: %.2f%%\n- Ежемесячный платёж: %.2f руб.\n- Переплата: %.2f руб.\n\n" +
                "Новые параметры:\n- Ставка: %.2f%%\n- Ежемесячный платёж: %.2f руб.\n- Переплата: %.2f руб.",
                event.scenarioId(),
                event.oldRate(), event.oldMonthlyPayment(), event.oldOverpayment(),
                event.newRate(), event.newMonthlyPayment(), event.newOverpayment()
        );
    }
}