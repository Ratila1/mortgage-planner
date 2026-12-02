package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.ScenarioRecalculated;
import dev.nosurprise.notification.config.RabbitConfig;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.client.UserServiceClient;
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
import java.util.Optional;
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
    private final UserServiceClient userServiceClient;
    private final StringRedisTemplate redis;

    public ScenarioRecalculatedConsumer(NotificationService notificationService,
                                        MailService mailService,
                                        UserServiceClient userServiceClient,
                                        StringRedisTemplate redis) {
        this.notificationService = notificationService;
        this.mailService = mailService;
        this.userServiceClient = userServiceClient;
        this.redis = redis;
    }

    @RabbitListener(queues = RabbitConfig.SCENARIO_RECALCULATED_Q)
    public void on(ScenarioRecalculated event) {
        if (event == null || event.eventId() == null || event.userId() == null
                || event.scenarioId() == null || event.calcId() == null || event.oldRate() == null
                || event.newRate() == null || event.oldMonthlyPayment() == null
                || event.newMonthlyPayment() == null || event.oldOverpayment() == null
                || event.newOverpayment() == null) {
            log.warn("Received invalid ScenarioRecalculated event");
            throw new IllegalArgumentException("invalid ScenarioRecalculated event");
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
                    "SCENARIO_RECALCULATED",
                    "Сценарий ипотеки пересчитан",
                    buildBody(event),
                    "/scenarios/" + event.scenarioId()
            );
            notification.setPayload(Map.of(
                    "scenarioId", event.scenarioId().toString(),
                    "calcId", event.calcId(),
                    "oldRate", event.oldRate().toPlainString(),
                    "newRate", event.newRate().toPlainString(),
                    "oldMonthlyPayment", event.oldMonthlyPayment().toPlainString(),
                    "newMonthlyPayment", event.newMonthlyPayment().toPlainString(),
                    "oldOverpayment", event.oldOverpayment().toPlainString(),
                    "newOverpayment", event.newOverpayment().toPlainString()
            ));
            notificationService.createIfAbsent(notification);

            // Отправляем email пользователю (email получаем из user-service).
            Optional<String> emailOpt = userServiceClient.getUserEmail(event.userId());
            if (emailOpt.isPresent()) {
                Map<String, String> data = new HashMap<>();
                data.put("scenarioId", event.scenarioId().toString());
                data.put("oldRate", String.format("%.2f", event.oldRate()));
                data.put("oldMonthlyPayment", String.format("%.2f", event.oldMonthlyPayment()));
                data.put("oldOverpayment", String.format("%.2f", event.oldOverpayment()));
                data.put("newRate", String.format("%.2f", event.newRate()));
                data.put("newMonthlyPayment", String.format("%.2f", event.newMonthlyPayment()));
                data.put("newOverpayment", String.format("%.2f", event.newOverpayment()));
                data.put("link", "/scenarios/" + event.scenarioId());
                mailService.sendFromTemplate(emailOpt.get(), "scenario.recalculated", "ru", data);
            } else {
                log.warn("User email not found for user {}, skipping email", event.userId());
            }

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