package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.domain.OutboxEvent;
import dev.nosurprise.mortgage.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Сервис outbox для надёжной публикации событий (§Этап C: паттерн Transactional Outbox).
 * События сохраняются в MongoDB в одной транзакции с бизнес-данными,
 * затем relay-агент публикует их в RabbitMQ.
 */
@Service
public class OutboxService {

    private final OutboxEventRepository repository;

    public OutboxService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    /**
     * Сохраняет событие в outbox в рамках текущей транзакции.
     */
    @Transactional
    public OutboxEvent save(OutboxEvent event) {
        if (repository.existsByEventId(event.getEventId())) {
            return repository.findByEventId(event.getEventId()).orElseThrow();
        }
        event.setCreatedAt(Instant.now());
        event.setStatus("NEW");
        return repository.save(event);
    }

    /**
     * Сохраняет событие с автогенерацией eventId.
     */
    @Transactional
    public OutboxEvent save(String eventType, String payload, int schemaVersion, Instant occurredAt) {
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID().toString(), eventType, payload, schemaVersion, occurredAt
        );
        return save(event);
    }
}