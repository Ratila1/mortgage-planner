package dev.nosurprise.notification.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJavaTypeMapper;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Объявление RabbitMQ-сущностей notification-service (§MICROLOANS.md).
 * Обменник {@code domain.events} общий для всех сервисов.
 * Очереди с DLX для обработки ошибок.
 */
@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";

    // Routing keys
    public static final String MAIL_REQUESTED_RK = "mail.requested";
    public static final String SCENARIO_RECALCULATED_RK = "scenario.recalculated";
    public static final String OFFER_RATE_CHANGED_RK = "offer.rate.changed";
    public static final String PDF_READY_RK = "pdf.ready";
    public static final String LOAN_STATUS_CHANGED_RK = "loan.status.changed";

    // Queue names
    public static final String MAIL_REQUESTED_Q = "mail.requested.q";
    public static final String MAIL_REQUESTED_DLQ = "mail.requested.q.dlq";
    public static final String SCENARIO_RECALCULATED_Q = "scenario.recalculated.q";
    public static final String SCENARIO_RECALCULATED_DLQ = "scenario.recalculated.q.dlq";
    public static final String OFFER_RATE_CHANGED_Q = "offer.rate.changed.q";
    public static final String OFFER_RATE_CHANGED_DLQ = "offer.rate.changed.q.dlq";
    public static final String PDF_READY_Q = "pdf.ready.q";
    public static final String PDF_READY_DLQ = "pdf.ready.q.dlq";
    public static final String LOAN_STATUS_CHANGED_Q = "loan.status.changed.q";
    public static final String LOAN_STATUS_CHANGED_DLQ = "loan.status.changed.q.dlq";

    @Bean
    Declarables notificationRabbitDeclarables() {
        TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
        TopicExchange dlx = new TopicExchange(DLX_EXCHANGE, true, false);

        Queue mailQ = QueueBuilder.durable(MAIL_REQUESTED_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(MAIL_REQUESTED_RK)
                .build();
        Queue mailDlq = QueueBuilder.durable(MAIL_REQUESTED_DLQ).build();

        Queue scenarioQ = QueueBuilder.durable(SCENARIO_RECALCULATED_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(SCENARIO_RECALCULATED_RK)
                .build();
        Queue scenarioDlq = QueueBuilder.durable(SCENARIO_RECALCULATED_DLQ).build();

        Queue offerQ = QueueBuilder.durable(OFFER_RATE_CHANGED_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(OFFER_RATE_CHANGED_RK)
                .build();
        Queue offerDlq = QueueBuilder.durable(OFFER_RATE_CHANGED_DLQ).build();

        Queue pdfQ = QueueBuilder.durable(PDF_READY_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(PDF_READY_RK)
                .build();
        Queue pdfDlq = QueueBuilder.durable(PDF_READY_DLQ).build();

        Queue loanQ = QueueBuilder.durable(LOAN_STATUS_CHANGED_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(LOAN_STATUS_CHANGED_RK)
                .build();
        Queue loanDlq = QueueBuilder.durable(LOAN_STATUS_CHANGED_DLQ).build();

        Binding mailBinding = BindingBuilder.bind(mailQ).to(events).with(MAIL_REQUESTED_RK);
        Binding mailDlqBinding = BindingBuilder.bind(mailDlq).to(dlx).with(MAIL_REQUESTED_RK);

        Binding scenarioBinding = BindingBuilder.bind(scenarioQ).to(events).with(SCENARIO_RECALCULATED_RK);
        Binding scenarioDlqBinding = BindingBuilder.bind(scenarioDlq).to(dlx).with(SCENARIO_RECALCULATED_RK);

        Binding offerBinding = BindingBuilder.bind(offerQ).to(events).with(OFFER_RATE_CHANGED_RK);
        Binding offerDlqBinding = BindingBuilder.bind(offerDlq).to(dlx).with(OFFER_RATE_CHANGED_RK);

        Binding pdfBinding = BindingBuilder.bind(pdfQ).to(events).with(PDF_READY_RK);
        Binding pdfDlqBinding = BindingBuilder.bind(pdfDlq).to(dlx).with(PDF_READY_RK);

        Binding loanBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_STATUS_CHANGED_RK);
        Binding loanDlqBinding = BindingBuilder.bind(loanDlq).to(dlx).with(LOAN_STATUS_CHANGED_RK);

        return new Declarables(
                events, dlx,
                mailQ, mailDlq, mailBinding, mailDlqBinding,
                scenarioQ, scenarioDlq, scenarioBinding, scenarioDlqBinding,
                offerQ, offerDlq, offerBinding, offerDlqBinding,
                pdfQ, pdfDlq, pdfBinding, pdfDlqBinding,
                loanQ, loanDlq, loanBinding, loanDlqBinding
        );
    }

    /**
     * JSON-конвертер для RabbitTemplate: события читаются как JSON-records.
     * <p>
     * Тип берём из параметра слушателя (INFERRED), а не из заголовка {@code __TypeId__}: издатели
     * (auth-service, user-service, монолит) объявляют собственную копию события в своём пакете, и
     * такого класса в этом сервисе нет — конвертация по заголовку падала с «Failed to convert message».
     */
    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        var converter = new JacksonJsonMessageConverter();
        converter.setTypePrecedence(JacksonJavaTypeMapper.TypePrecedence.INFERRED);
        return converter;
    }
}