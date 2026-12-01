package dev.nosurprise.pdf.config;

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
 * Объявление RabbitMQ-сущностей pdf-service (§RabbitMQ pdf-service).
 * Обменник {@code domain.events} общий для всех сервисов; очередь {@code export.pdf.q}
 * потребляет события {@code export.pdf.requested} с идемпотентной обработкой.
 */
@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";
    public static final String EXPORT_PDF_Q = "export.pdf.q";
    public static final String EXPORT_PDF_DLQ = "export.pdf.q.dlq";
    public static final String EXPORT_PDF_REQUESTED_RK = "export.pdf.requested";

    @Bean
    Declarables rabbitPdfDeclarables() {
        TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
        TopicExchange dlx = new TopicExchange(DLX_EXCHANGE, true, false);

        Queue queue = QueueBuilder.durable(EXPORT_PDF_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(EXPORT_PDF_REQUESTED_RK)
                .build();
        Queue dlq = QueueBuilder.durable(EXPORT_PDF_DLQ).build();

        Binding binding = BindingBuilder.bind(queue).to(events).with(EXPORT_PDF_REQUESTED_RK);
        Binding dlqBinding = BindingBuilder.bind(dlq).to(dlx).with(EXPORT_PDF_REQUESTED_RK);

        return new Declarables(events, dlx, queue, dlq, binding, dlqBinding);
    }

    /** JSON-конвертер для RabbitTemplate: события- записы/читаются как JSON-records. */
    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
