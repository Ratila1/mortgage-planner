package dev.nosurprise.mortgage.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/**
 * Событие outbox в MongoDB (§Этап C: коллекция outbox_events).
 * Паттерн Transactional Outbox для надёжной публикации событий в RabbitMQ.
 */
@Document(collection = "outbox_events")
public class OutboxEvent {

    @Id
    private String id;

    @Indexed(unique = true)
    private String eventId;

    private String eventType;
    private String payload;
    private int schemaVersion;

    private Instant occurredAt;
    private Instant createdAt;

    // Статус обработки relay-ом
    private String status; // NEW, PUBLISHED, FAILED
    private int retryCount;
    private Instant lastAttemptAt;
    private String lastError;

    // Конструкторы
    public OutboxEvent() {}

    public OutboxEvent(String eventId, String eventType, String payload, int schemaVersion, Instant occurredAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.payload = payload;
        this.schemaVersion = schemaVersion;
        this.occurredAt = occurredAt;
        this.createdAt = Instant.now();
        this.status = "NEW";
        this.retryCount = 0;
    }

    // Геттеры/сеттеры
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public int getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(int schemaVersion) { this.schemaVersion = schemaVersion; }

    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }

    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public void setLastAttemptAt(Instant lastAttemptAt) { this.lastAttemptAt = lastAttemptAt; }

    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
}