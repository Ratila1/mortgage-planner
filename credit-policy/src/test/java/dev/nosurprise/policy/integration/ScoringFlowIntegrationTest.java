package dev.nosurprise.policy.integration;

import dev.nosurprise.policy.blacklist.BlacklistClient;
import dev.nosurprise.policy.config.RabbitConfig;
import dev.nosurprise.policy.scoring.ScoringCompleted;
import dev.nosurprise.policy.scoring.ScoringRequested;
import dev.nosurprise.policy.scoring.ScoringResultRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Полный путь через брокер (CREDIT_POLICY.md §7.2): loan.scoring.requested → расчёт → loan.scoring.completed.
 * Повторная доставка того же requestId не создаёт второй расчёт и возвращает тот же результат.
 * Сервис чёрного списка имитируется (BLACKLIST.md §7).
 */
@Tag("integration")
@Testcontainers
@SpringBootTest(properties = {"app.policy.jwt-secret=integration-secret-integration-secret-1",
        "app.policy.blacklist.service-key=integration-service-key"})
class ScoringFlowIntegrationTest {

    private static final String RESULT_Q = "test.scoring-result.q";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management-alpine");

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    AmqpAdmin admin;

    @Autowired
    ScoringResultRepository results;

    @MockitoBean
    BlacklistClient blacklist;

    @BeforeEach
    void bindResultQueue() {
        Queue queue = new Queue(RESULT_Q, false, false, true);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(new TopicExchange(RabbitConfig.EVENTS_EXCHANGE))
                .with(ScoringCompleted.ROUTING_KEY));
        admin.purgeQueue(RESULT_Q);
    }

    @Test
    void requestIsScoredAndRedeliveryReturnsTheSameResult() {
        UUID requestId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        ScoringRequested request = request(requestId, applicationId, "+375291234567");

        rabbit.convertAndSend(RabbitConfig.EVENTS_EXCHANGE, ScoringRequested.ROUTING_KEY, request);
        ScoringCompleted first = receive();
        rabbit.convertAndSend(RabbitConfig.EVENTS_EXCHANGE, ScoringRequested.ROUTING_KEY, request);
        ScoringCompleted second = receive();

        assertThat(first.requestId()).isEqualTo(requestId);
        assertThat(first.applicationId()).isEqualTo(applicationId);
        assertThat(first.ratingClass()).isEqualTo("B1");
        assertThat(first.points()).isEqualTo(314);
        assertThat(first.decision()).isEqualTo("RECOMMEND");
        assertThat(second.eventId()).isEqualTo(first.eventId());
        assertThat(results.findByApplicationIdOrderByCreatedAtDesc(applicationId)).hasSize(1);
        // Повторная доставка отдаёт сохранённый результат — чёрный список второй раз не спрашиваем.
        verify(blacklist, times(1)).isBlacklisted(eq("+375291234567"), any(), any(), any(), any());
    }

    @Test
    void blacklistedApplicantGetsStopFactor() {
        given(blacklist.isBlacklisted(eq("+375297777777"), any(), any(), any(), any())).willReturn(true);
        UUID applicationId = UUID.randomUUID();

        rabbit.convertAndSend(RabbitConfig.EVENTS_EXCHANGE, ScoringRequested.ROUTING_KEY,
                request(UUID.randomUUID(), applicationId, "+375297777777"));
        ScoringCompleted result = receive();

        assertThat(result.applicationId()).isEqualTo(applicationId);
        assertThat(result.ratingClass()).isEqualTo("F");
        assertThat(result.decision()).isEqualTo("AUTO_REJECT");
        assertThat(result.reasons()).containsExactly("BLACKLISTED");
    }

    private static ScoringRequested request(UUID requestId, UUID applicationId, String phone) {
        return new ScoringRequested(UUID.randomUUID(), Instant.now(), requestId, applicationId, UUID.randomUUID(),
                new ScoringRequested.Applicant("Иванова", "Анна", null, phone,
                        LocalDate.now().minusYears(45), "FEMALE", "BY", "Минск"),
                new ScoringRequested.Loan(UUID.randomUUID(), "Лечение", new BigDecimal("0.80"),
                        new BigDecimal("500.00"), 10, new BigDecimal("570.00"), new BigDecimal("1500.00")),
                new ScoringRequested.History(3, 3, 0, 0, false, 0));
    }

    private ScoringCompleted receive() {
        ScoringCompleted message = rabbit.receiveAndConvert(RESULT_Q, 10_000,
                new ParameterizedTypeReference<ScoringCompleted>() {
                });
        assertThat(message).as("scoring result within 10 s").isNotNull();
        return message;
    }
}
