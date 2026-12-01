package dev.nosurprise.mortgage.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Объявление RabbitMQ-сущностей mortgage-service (§Этап C).
 * Обменник {@code domain.events} общий для всех сервисов.
 * Очередь {@code offer.rate.changed.q} потребляет события изменения ставок офферов.
 * Публикует события {@code scenario.recalculated}.
 */
@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";

    // Routing keys
    public static final String OFFER_RATE_CHANGED_RK = "offer.rate.changed";
    public static final String SCENARIO_RECALCULATED_RK = "scenario.recalculated";

    // Queue names
    public static final String OFFER_RATE_CHANGED_Q = "offer.rate.changed.q";
    public static final String OFFER_RATE_CHANGED_DLQ = "offer.rate.changed.q.dlq";

    @Bean
    Declarables mortgageRabbitDeclarables() {
        TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
        TopicExchange dlx = new TopicExchange(DLX_EXCHANGE, true, false);

        Queue offerQ = QueueBuilder.durable(OFFER_RATE_CHANGED_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(OFFER_RATE_CHANGED_RK)
                .build();
        Queue offerDlq = QueueBuilder.durable(OFFER_RATE_CHANGED_DLQ).build();

        Binding offerBinding = BindingBuilder.bind(offerQ).to(events).with(OFFER_RATE_CHANGED_RK);
        Binding offerDlqBinding = BindingBuilder.bind(offerDlq).to(dlx).with(OFFER_RATE_CHANGED_RK);

        return new Declarables(events, dlx, offerQ, offerDlq, offerBinding, offerDlqBinding);
    }

    /** JSON-конвертер для RabbitTemplate. */
    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}