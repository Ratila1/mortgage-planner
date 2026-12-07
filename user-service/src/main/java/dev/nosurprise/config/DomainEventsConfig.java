package dev.nosurprise.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Event topology shared with Auth and SMS: user.* events are published through the transactional
 * outbox relay into the durable topic exchange domain.events.
 */
@Configuration
public class DomainEventsConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";

    @Bean
    Declarables domainEventsDeclarables() {
        return new Declarables(
                new TopicExchange(EVENTS_EXCHANGE, true, false),
                new TopicExchange(DLX_EXCHANGE, true, false));
    }

    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
