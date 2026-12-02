package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.domain.OutboxEvent;
import dev.nosurprise.mortgage.repository.OutboxEventRepository;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Relay-агент outbox: опрашивает коллекцию outbox_events и публикует события в RabbitMQ.
 * Запускается по расписанию (@Scheduled).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final String eventsExchange;
    private final int batchSize;
    private final int maxRetries;

    public OutboxRelay(OutboxEventRepository repository, RabbitTemplate rabbitTemplate,
                       @Value("${spring.rabbitmq.exchange:domain.events}") String eventsExchange,
                       @Value("${app.mortgage.outbox.batch-size:100}") int batchSize,
                       @Value("${app.mortgage.outbox.max-retries:5}") int maxRetries) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.eventsExchange = eventsExchange;
        this.batchSize = batchSize;
        this.maxRetries = maxRetries;
    }

    /**
     * Периодический опрос outbox и публикация событий.
     * Запускается каждые 5 секунд (настраивается через app.mortgage.outbox.poll-interval).
     */
    @Scheduled(fixedDelayString = "${app.mortgage.outbox.poll-interval:5000}")
    @Transactional
    public void processOutbox() {
        var page = repository.findByStatusOrderByCreatedAtAsc("NEW", org.springframework.data.domain.PageRequest.of(0, batchSize));
        List<OutboxEvent> events = page.getContent();
        if (events.isEmpty()) {
            return;
        }

        for (OutboxEvent event : events) {
            try {
                publishEvent(event);
                event.setStatus("PUBLISHED");
                repository.save(event);
                log.debug("Published outbox event {} type {}", event.getEventId(), event.getEventType());
            } catch (Exception ex) {
                event.setRetryCount(event.getRetryCount() + 1);
                event.setLastAttemptAt(java.time.Instant.now());
                event.setLastError(ex.getMessage());
                if (event.getRetryCount() >= maxRetries) {
                    event.setStatus("FAILED");
                    log.error("Outbox event {} failed after {} retries: {}", event.getEventId(), maxRetries, ex.getMessage(), ex);
                } else {
                    event.setStatus("NEW"); // будет повторно попытка
                    log.warn("Outbox event {} publish failed (retry {}/{}): {}", event.getEventId(), event.getRetryCount(), maxRetries, ex.getMessage());
                }
                repository.save(event);
            }
        }
    }

    private void publishEvent(OutboxEvent event) {
        String routingKey = mapEventTypeToRoutingKey(event.getEventType());
        rabbitTemplate.send(eventsExchange, routingKey, MessageBuilder
                .withBody(event.getPayload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build());
    }

    private String mapEventTypeToRoutingKey(String eventType) {
        return switch (eventType) {
            case "scenario.recalculated" -> "scenario.recalculated";
            case "offer.rate.changed" -> "offer.rate.changed";
            case "mail.requested" -> "mail.requested";
            case "pdf.ready" -> "pdf.ready";
            default -> eventType;
        };
    }
}