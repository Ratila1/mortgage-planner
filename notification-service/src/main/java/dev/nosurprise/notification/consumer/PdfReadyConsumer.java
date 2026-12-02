package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.PdfReady;
import dev.nosurprise.notification.config.RabbitConfig;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.service.MailService;
import dev.nosurprise.notification.service.NotificationService;
import dev.nosurprise.notification.client.UserServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Consumer события pdf.ready (§MICROLOANS.md: notification-service).
 * Создаёт уведомление PDF_READY в ленте пользователя и отправляет email
 * о готовности PDF сценария.
 */
@Component
public class PdfReadyConsumer {

    private static final Logger log = LoggerFactory.getLogger(PdfReadyConsumer.class);
    static final String IDEMPOTENCY_PREFIX = "pdf:ready:";

    private final NotificationService notificationService;
    private final MailService mailService;
    private final UserServiceClient userServiceClient;
    private final StringRedisTemplate redis;

    public PdfReadyConsumer(NotificationService notificationService,
                            MailService mailService,
                            UserServiceClient userServiceClient,
                            StringRedisTemplate redis) {
        this.notificationService = notificationService;
        this.mailService = mailService;
        this.userServiceClient = userServiceClient;
        this.redis = redis;
    }

    @RabbitListener(queues = RabbitConfig.PDF_READY_Q)
    public void on(PdfReady event) {
        if (event == null || event.eventId() == null || event.ownerId() == null
                || event.scenarioId() == null || event.pdfId() == null || event.fileName() == null) {
            log.warn("Received invalid PdfReady event");
            throw new IllegalArgumentException("invalid PdfReady event");
        }

        String key = IDEMPOTENCY_PREFIX + event.eventId();
        String done = redis.opsForValue().get(key);
        if ("done".equals(done)) {
            log.info("PdfReady event {} already processed, skipping", event.eventId());
            return;
        }
        Boolean claimed = redis.opsForValue().setIfAbsent(key, "claimed", Duration.ofMinutes(15));
        if (!Boolean.TRUE.equals(claimed)) {
            log.info("PdfReady event {} is being processed elsewhere, skipping", event.eventId());
            return;
        }

        try {
            Notification notification = new Notification(
                    event.ownerId(),
                    event.eventId().toString(),
                    "PDF_READY",
                    "PDF готов",
                    buildBody(event),
                    "/scenarios/" + event.scenarioId());
            notification.setPayload(Map.of(
                    "scenarioId", event.scenarioId().toString(),
                    "calcId", event.calcId() == null ? "" : event.calcId().toString(),
                    "fileId", event.pdfId().toString(),
                    "fileName", event.fileName(),
                    "downloadUrl", "/scenarios/" + event.scenarioId() + "/pdf"
            ));
            notificationService.createIfAbsent(notification);

            Optional<String> emailOpt = userServiceClient.getUserEmail(event.ownerId());
            if (emailOpt.isPresent()) {
                Map<String, String> data = new HashMap<>();
                data.put("scenarioId", event.scenarioId().toString());
                data.put("fileName", event.fileName());
                data.put("link", "/scenarios/" + event.scenarioId());
                mailService.sendFromTemplate(emailOpt.get(), "pdf.ready", "ru", data);
            } else {
                log.warn("User email not found for user {}, skipping email", event.ownerId());
            }

            redis.opsForValue().set(key, "done", Duration.ofDays(7));
        } catch (Exception ex) {
            redis.delete(key);
            log.error("Failed to process PdfReady event {}", event.eventId(), ex);
            throw ex;
        }
    }

    private String buildBody(PdfReady event) {
        return String.format(
                "Ваш PDF-документ (ID: %s, файл: %s) успешно сгенерирован и готов к скачиванию.\n\n" +
                        "Скачать: /scenarios/%s",
                event.pdfId(),
                event.fileName(),
                event.scenarioId());
    }
}
