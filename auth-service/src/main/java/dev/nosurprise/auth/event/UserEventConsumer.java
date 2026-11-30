package dev.nosurprise.auth.event;

import dev.nosurprise.auth.service.BlockedFlagStore;
import dev.nosurprise.auth.service.RefreshTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Consumer of user.blocked / user.unblocked / user.roles.changed (queue auth.user-events.q).
 * Block: all refresh tokens are removed and auth:blocked:{userId} is set; unblock clears the flag;
 * roles.changed removes all refresh tokens so new roles require a fresh login.
 * Idempotency: Redis SET NX auth:processed:{eventId} with a 7-day TTL.
 */
@Component
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);

    public static final String QUEUE = "auth.user-events.q";
    public static final String RK_BLOCKED = "user.blocked";
    public static final String RK_UNBLOCKED = "user.unblocked";
    public static final String RK_ROLES_CHANGED = "user.roles.changed";

    private final RefreshTokenService refreshTokenService;
    private final BlockedFlagStore blockedFlags;

    public UserEventConsumer(RefreshTokenService refreshTokenService, BlockedFlagStore blockedFlags) {
        this.refreshTokenService = refreshTokenService;
        this.blockedFlags = blockedFlags;
    }

    @RabbitListener(queues = QUEUE)
    public void on(UserEventMessage event, @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) {
        if (event == null || event.eventId() == null || event.userId() == null) {
            throw new IllegalArgumentException("invalid user event: " + event);
        }
        if (!blockedFlags.claimEvent(event.eventId())) {
            return;
        }
        UUID userId = event.userId();
        switch (routingKey) {
            case RK_BLOCKED -> {
                refreshTokenService.revokeAll(userId);
                blockedFlags.markBlocked(userId);
                log.info("user {} blocked: refresh tokens revoked", userId);
            }
            case RK_UNBLOCKED -> {
                blockedFlags.clear(userId);
                log.info("user {} unblocked: blocked flag cleared", userId);
            }
            case RK_ROLES_CHANGED -> {
                refreshTokenService.revokeAll(userId);
                log.info("user {} roles changed to {}: refresh tokens revoked", userId, event.roles());
            }
            default -> log.warn("unexpected user event routing key: {}", routingKey);
        }
    }
}
