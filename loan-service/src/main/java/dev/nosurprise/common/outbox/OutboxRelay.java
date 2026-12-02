package dev.nosurprise.common.outbox;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Оправляет события из outbox_events в RabbitMQ. Запускается по расписанию. */
@Component
public class OutboxRelay {

    private final OutboxEventRepository repository;
    private final RabbitTemplate rabbit;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int maxAttempts;
    private final int batchSize;

    public OutboxRelay(OutboxEventRepository repository, RabbitTemplate rabbit, ObjectMapper objectMapper,
                       JdbcTemplate jdbc, Clock clock,
                       @Value("${app.outbox.max-attempts:10}") int maxAttempts,
                       @Value("${app.outbox.batch-size:100}") int batchSize) {
        this.repository = repository;
        this.rabbit = rabbit;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:1000}")
    @Transactional
    public void sendPending() {
        Instant now = clock.instant();
        List<OutboxEvent> events = repository.findUnpublished(batchSize);
        for (OutboxEvent event : events) {
            try {
                rabbit.convertAndSend(event.getEventType(), event.getPayload());
                event.setPublishedAt(now);
                repository.save(event);
                jdbc.update("INSERT INTO processed_events (consumer, event_id) VALUES ('outbox-relay', ?) "
                        + "ON CONFLICT DO NOTHING", event.getEventId());
            } catch (Exception ex) {
                event.setAttempts(event.getAttempts() + 1);
                event.setLastError(ex.getMessage());
                repository.save(event);
            }
        }
    }
}
