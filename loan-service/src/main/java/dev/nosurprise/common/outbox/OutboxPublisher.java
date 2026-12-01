package dev.nosurprise.common.outbox;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;

/** Один способ отправить доменное событие из бизнес-кода: пишет в outbox_events в текущей транзакции. */
@Component
public class OutboxPublisher {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxPublisher(OutboxEventRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String routingKey, String aggregateType, Object aggregateId, OutboxMessage message) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(message);
        } catch (Exception ex) {
            throw new IllegalStateException("cannot serialise outbox message", ex);
        }
        repository.save(new OutboxEvent(message.eventId(), aggregateType, String.valueOf(aggregateId),
                routingKey, payload, clock.instant()));
    }
}
