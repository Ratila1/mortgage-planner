package dev.nosurprise.notification.consumer;

import dev.nosurprise.notification.config.RabbitConfig;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Component
public class LoanApplicationNotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(LoanApplicationNotificationConsumer.class);
    private static final String IDEMPOTENCY_PREFIX = "loan:notification:";

    private final NotificationService notificationService;
    private final StringRedisTemplate redis;

    public LoanApplicationNotificationConsumer(NotificationService notificationService, StringRedisTemplate redis) {
        this.notificationService = notificationService;
        this.redis = redis;
    }

    @RabbitListener(queues = RabbitConfig.LOAN_STATUS_CHANGED_Q)
    public void on(LoanApplicationStatusEvent event) {
        if (event == null || event.eventId() == null || event.userId() == null
                || event.applicationId() == null || event.status() == null) {
            throw new IllegalArgumentException("invalid loan application notification event");
        }
        String notificationType = notificationType(event.status());
        if (notificationType == null) {
            log.debug("Skipping loan event {} with non-notification status {}", event.eventId(), event.status());
            return;
        }

        String key = IDEMPOTENCY_PREFIX + event.eventId();
        if ("done".equals(redis.opsForValue().get(key))) {
            return;
        }
        Boolean claimed = redis.opsForValue().setIfAbsent(key, "claimed", Duration.ofMinutes(15));
        if (!Boolean.TRUE.equals(claimed)) {
            return;
        }
        try {
            Notification notification = new Notification(
                    event.userId(),
                    event.eventId().toString(),
                    notificationType,
                    title(notificationType),
                    title(notificationType),
                    "/cabinet/applications"
            );
            Map<String, Object> payload = new HashMap<>();
            payload.put("applicationId", event.applicationId().toString());
            payload.put("cardUrl", "/loans/" + event.applicationId());
            if ("CONTRACT_READY".equals(event.status())) {
                payload.put("contractUrl",
                        "/api/loans/applications/" + event.applicationId() + "/documents/contract");
            }
            notification.setPayload(payload);
            notificationService.createIfAbsent(notification);
            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process loan notification event {}", event.eventId(), ex);
            throw ex;
        }
    }

    private static String notificationType(String status) {
        return switch (status) {
            case "APPROVED" -> "LOAN_APPROVED";
            case "REJECTED" -> "LOAN_REJECTED";
            case "ACTIVE" -> "LOAN_ISSUED";
            case "EXPIRED" -> "LOAN_EXPIRED";
            case "REPAID" -> "LOAN_REPAID";
            case "OVERDUE", "OVERDUE_REMINDER" -> "LOAN_OVERDUE";
            case "CONTRACT_READY" -> "LOAN_CONTRACT_READY";
            default -> null;
        };
    }

    private static String title(String type) {
        return switch (type) {
            case "LOAN_APPROVED" -> "Заявка на микрозайм одобрена";
            case "LOAN_REJECTED" -> "Заявку на микрозайм отклонили";
            case "LOAN_ISSUED" -> "Заём выдан";
            case "LOAN_EXPIRED" -> "Срок подписания истёк";
            case "LOAN_REPAID" -> "Заём закрыт";
            case "LOAN_OVERDUE" -> "Заём просрочен";
            case "LOAN_CONTRACT_READY" -> "Договор готов";
            default -> throw new IllegalArgumentException("unsupported loan notification type: " + type);
        };
    }
}
