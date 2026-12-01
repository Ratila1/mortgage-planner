package dev.nosurprise.auth.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Rabbit topology of Auth: the shared domain.events exchange (Auth publishes mail.requested) and
 * its own user-events queue with a DLQ, bound to the three user.* keys it consumes.
 */
@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";
    public static final String USER_EVENTS_Q = "auth.user-events.q";
    public static final String USER_EVENTS_DLQ = "auth.user-events.q.dlq";

    @Bean
    Declarables authRabbitDeclarables() {
        TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
        TopicExchange dlx = new TopicExchange(DLX_EXCHANGE, true, false);

        Queue userEvents = QueueBuilder.durable(USER_EVENTS_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                // All user.* dead letters go to the dedicated DLQ key, not back to the original key.
                .deadLetterRoutingKey(USER_EVENTS_DLQ)
                .build();
        Queue userEventsDlq = QueueBuilder.durable(USER_EVENTS_DLQ).build();

        return new Declarables(events, dlx, userEvents, userEventsDlq,
                bind(userEvents, events, "user.blocked"),
                bind(userEvents, events, "user.unblocked"),
                bind(userEvents, events, "user.roles.changed"),
                bind(userEventsDlq, dlx, USER_EVENTS_DLQ));
    }

    private static Binding bind(Queue queue, TopicExchange exchange, String routingKey) {
        return BindingBuilder.bind(queue).to(exchange).with(routingKey);
    }

    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
