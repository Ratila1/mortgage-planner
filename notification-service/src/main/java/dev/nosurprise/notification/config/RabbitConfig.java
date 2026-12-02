package dev.nosurprise.notification.config;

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
 * Объявление RabbitMQ-сущностей notification-service (§MICROLOANS.md).
 * Обменник {@code domain.events} общий для всех сервисов.
 * Очереди с DLX для обработки ошибок.
 *
 * <p>Событие {@code offer.rate.changed} здесь НЕ потребляется: его публикует
 * и тут же потребляет только mortgage-service (для пересчёта сценариев), а
 * notification-service реагирует уже на {@code scenario.recalculated}. Ранее
 * notification-service объявлял ту же очередь {@code offer.rate.changed.q}, что
 * и mortgage-service, из-за чего оба сервиса становились конкурирующими
 * потребителями одной очереди и событие терялось (пересчёт/уведомление не
 * срабатывали).
 */
@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";

    // Routing keys
    public static final String MAIL_REQUESTED_RK = "mail.requested";
    public static final String SCENARIO_RECALCULATED_RK = "scenario.recalculated";
    public static final String PDF_READY_RK = "pdf.ready";
    public static final String LOAN_APPROVED_RK = "loan.application.approved";
    public static final String LOAN_REJECTED_RK = "loan.application.rejected";
    public static final String LOAN_SIGNED_RK = "loan.application.signed";
    public static final String LOAN_EXPIRED_RK = "loan.application.expired";
    public static final String LOAN_REPAID_RK = "loan.application.repaid";
    public static final String LOAN_OVERDUE_RK = "loan.application.overdue";
    public static final String LOAN_CONTRACT_READY_RK = "loan.contract.ready";

    // Queue names
    public static final String MAIL_REQUESTED_Q = "mail.requested.q";
    public static final String MAIL_REQUESTED_DLQ = "mail.requested.q.dlq";
    public static final String SCENARIO_RECALCULATED_Q = "scenario.recalculated.q";
    public static final String SCENARIO_RECALCULATED_DLQ = "scenario.recalculated.q.dlq";
    public static final String PDF_READY_Q = "pdf.ready.q";
    public static final String PDF_READY_DLQ = "pdf.ready.q.dlq";
    public static final String LOAN_STATUS_CHANGED_Q = "notification.loan.q";
    public static final String LOAN_STATUS_CHANGED_DLQ = "notification.loan.q.dlq";
    public static final String LOAN_STATUS_CHANGED_DLX_RK = "notification.loan";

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

        Queue pdfQ = QueueBuilder.durable(PDF_READY_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(PDF_READY_RK)
                .build();
        Queue pdfDlq = QueueBuilder.durable(PDF_READY_DLQ).build();

        Queue loanQ = QueueBuilder.durable(LOAN_STATUS_CHANGED_Q)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(LOAN_STATUS_CHANGED_DLX_RK)
                .build();
        Queue loanDlq = QueueBuilder.durable(LOAN_STATUS_CHANGED_DLQ).build();

        Binding mailBinding = BindingBuilder.bind(mailQ).to(events).with(MAIL_REQUESTED_RK);
        Binding mailDlqBinding = BindingBuilder.bind(mailDlq).to(dlx).with(MAIL_REQUESTED_RK);

        Binding scenarioBinding = BindingBuilder.bind(scenarioQ).to(events).with(SCENARIO_RECALCULATED_RK);
        Binding scenarioDlqBinding = BindingBuilder.bind(scenarioDlq).to(dlx).with(SCENARIO_RECALCULATED_RK);

        Binding pdfBinding = BindingBuilder.bind(pdfQ).to(events).with(PDF_READY_RK);
        Binding pdfDlqBinding = BindingBuilder.bind(pdfDlq).to(dlx).with(PDF_READY_RK);

        Binding loanBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_APPROVED_RK);
        Binding loanRejectedBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_REJECTED_RK);
        Binding loanSignedBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_SIGNED_RK);
        Binding loanExpiredBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_EXPIRED_RK);
        Binding loanRepaidBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_REPAID_RK);
        Binding loanOverdueBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_OVERDUE_RK);
        Binding loanContractReadyBinding = BindingBuilder.bind(loanQ).to(events).with(LOAN_CONTRACT_READY_RK);
        Binding loanDlqBinding = BindingBuilder.bind(loanDlq).to(dlx).with(LOAN_STATUS_CHANGED_DLX_RK);

        return new Declarables(
                events, dlx,
                mailQ, mailDlq, mailBinding, mailDlqBinding,
                scenarioQ, scenarioDlq, scenarioBinding, scenarioDlqBinding,
                pdfQ, pdfDlq, pdfBinding, pdfDlqBinding,
                loanQ, loanDlq, loanBinding, loanRejectedBinding, loanSignedBinding, loanExpiredBinding,
                loanRepaidBinding, loanOverdueBinding, loanContractReadyBinding, loanDlqBinding
        );
    }

    /** JSON-конвертер для RabbitTemplate: события-записы/читаются как JSON-records. */
    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}