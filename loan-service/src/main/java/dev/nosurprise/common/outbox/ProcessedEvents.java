package dev.nosurprise.common.outbox;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class ProcessedEvents {

    private final JdbcTemplate jdbc;

    public ProcessedEvents(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markProcessed(String consumer, UUID eventId) {
        int inserted = jdbc.update("INSERT INTO processed_events (consumer, event_id) VALUES (?, ?) "
                + "ON CONFLICT DO NOTHING", consumer, eventId);
        return inserted == 1;
    }
}
