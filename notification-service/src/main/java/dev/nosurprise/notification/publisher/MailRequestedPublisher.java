package dev.nosurprise.notification.publisher;

import dev.nosurprise.common.event.MailRequested;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Публикация события mail.requested в topic-exchange domain.events.
 * Используется сервисами для отправки email через notification-service.
 */
@Component
public class MailRequestedPublisher {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String MAIL_REQUESTED_RK = "mail.requested";

    private final RabbitTemplate rabbitTemplate;

    public MailRequestedPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(MailRequested event) {
        rabbitTemplate.convertAndSend(EVENTS_EXCHANGE, MAIL_REQUESTED_RK, event);
    }
}