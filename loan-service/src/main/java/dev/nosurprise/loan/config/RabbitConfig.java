package dev.nosurprise.loan.config;

import dev.nosurprise.loan.application.LoanRoutingKeys;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/** Очереди микрозаймов в loan-service. Те же routing key, что в монолите. */
@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String DLX_EXCHANGE = "domain.events.dlx";

    public static final String CONTRACT_Q = "loan.contract.q";
    public static final String CREDIT_HISTORY_Q = "loan.credit-history.q";
    public static final String SCORING_RESULT_Q = "loan.scoring-result.q";
    public static final String SCORING_REQUEST_Q = "credit-policy.scoring-request.q";

    private static final String NOTIFICATION_Q = "notification.loan.q";
    private static final String NOTIFICATION_DLQ_RK = "notification.loan";
    private static final String SCORING_REQUEST_DLQ_RK = "credit-policy.scoring-request";

    @Bean
    Declarables rabbitLoanDeclarables() {
        TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
        TopicExchange dlx = new TopicExchange(DLX_EXCHANGE, true, false);
        List<Declarable> declarables = new ArrayList<>();

        addQueue(declarables, events, dlx, CONTRACT_Q, LoanRoutingKeys.APPROVED,
                List.of(LoanRoutingKeys.APPROVED, LoanRoutingKeys.CONTRACT_REQUESTED));
        addQueue(declarables, events, dlx, CREDIT_HISTORY_Q, LoanRoutingKeys.HISTORY_CHANGED,
                List.of(LoanRoutingKeys.HISTORY_CHANGED));
        addQueue(declarables, events, dlx, NOTIFICATION_Q, NOTIFICATION_DLQ_RK, List.of(
                LoanRoutingKeys.CONTRACT_READY, LoanRoutingKeys.REJECTED,
                LoanRoutingKeys.SIGNED, LoanRoutingKeys.EXPIRED, LoanRoutingKeys.REPAID, LoanRoutingKeys.OVERDUE));
        addQueue(declarables, events, dlx, SCORING_RESULT_Q, LoanRoutingKeys.SCORING_COMPLETED,
                List.of(LoanRoutingKeys.SCORING_COMPLETED));
        addQueue(declarables, events, dlx, SCORING_REQUEST_Q, SCORING_REQUEST_DLQ_RK,
                List.of(LoanRoutingKeys.SCORING_REQUESTED));
        return new Declarables(declarables);
    }

    @Bean
    MessageConverter jacksonJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    private static void addQueue(List<Declarable> declarables, TopicExchange events, TopicExchange dlx,
                                 String name, String deadLetterKey, List<String> routingKeys) {
        Queue queue = QueueBuilder.durable(name)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(deadLetterKey)
                .build();
        Queue dlq = QueueBuilder.durable(name + ".dlq").build();
        declarables.add(queue);
        declarables.add(dlq);
        for (String key : routingKeys) {
            Binding binding = BindingBuilder.bind(queue).to(events).with(key);
            declarables.add(binding);
        }
        declarables.add(BindingBuilder.bind(dlq).to(dlx).with(deadLetterKey));
    }
}
