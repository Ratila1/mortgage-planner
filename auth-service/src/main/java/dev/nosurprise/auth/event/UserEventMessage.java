package dev.nosurprise.auth.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** user.blocked / user.unblocked / user.roles.changed payload; the routing key tells which one it is. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserEventMessage(UUID eventId, Instant occurredAt, UUID userId, List<String> roles) {
}
