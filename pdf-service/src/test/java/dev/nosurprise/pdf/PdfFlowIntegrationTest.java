package dev.nosurprise.pdf;

import dev.nosurprise.common.event.ExportPdfRequested;
import dev.nosurprise.pdf.config.RabbitConfig;
import dev.nosurprise.pdf.domain.PdfDocument;
import dev.nosurprise.pdf.repository.PdfDocumentRepository;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Интеграционный тест потока PDF на реальной инфраструктуре (Testcontainers: Mongo + RabbitMQ).
 * Проверяет: приём export.pdf.requested → генерация → сохранение в GridFS + метаданные
 * → публикация pdf.ready → идемпотентность по eventId.
 */
@SpringBootTest
@Testcontainers
@Tag("integration")
@DisplayName("PDF flow: export.pdf.requested → GridFS → pdf.ready → idempotency")
class PdfFlowIntegrationTest {

    @Container
    @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-management");

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private PdfDocumentRepository repository;

    @Test
    @DisplayName("событие создаёт метаданные PDF и файл в GridFS, повторная доставка не даёт дубля")
    void exportCreatesPdfAndIsIdempotent() {
        UUID eventId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        ExportPdfRequested event = new ExportPdfRequested(
                eventId, Instant.now(), ExportPdfRequested.SCHEMA_VERSION,
                ownerId, "scenario", "mortgage-scenario", "calc-123", "document.pdf");

        rabbitTemplate.convertAndSend(RabbitConfig.EVENTS_EXCHANGE,
                RabbitConfig.EXPORT_PDF_REQUESTED_RK, event);

        await().atMost(java.time.Duration.ofSeconds(60))
                .untilAsserted(() -> {
                    assertThat(repository.existsByEventId(eventId.toString())).isTrue();
                    PdfDocument doc = repository.findByEventId(eventId.toString()).orElseThrow();
                    assertThat(doc.ownerType()).isEqualTo("scenario");
                    assertThat(doc.ownerId()).isEqualTo(ownerId.toString());
                    assertThat(doc.gridfsFileId()).isNotNull();
                    assertThat(doc.sizeBytes()).isGreaterThan(0);
                });

        // Файл в GridFS (бакет pdfs → коллекция pdfs.files с метаданными)
        final String[] bucket = {"pdfs.files"};
        await().atMost(java.time.Duration.ofSeconds(60))
                .untilAsserted(() -> {
                    Document file = mongoTemplate.getCollection("pdfs.files")
                            .find(new Document("metadata.eventId", eventId.toString())).first();
                    if (file == null) {
                        file = mongoTemplate.getCollection("fs.files")
                                .find(new Document("metadata.eventId", eventId.toString())).first();
                        if (file != null) {
                            bucket[0] = "fs.files";
                        }
                    }
                    assertThat(file).as("GridFS file for eventId " + eventId).isNotNull();
                    Document metadata = file.get("metadata", Document.class);
                    String contentType = file.getString("contentType");
                    if (contentType == null && metadata != null) {
                        contentType = metadata.getString("contentType");
                    }
                    assertThat(contentType).isEqualTo("application/pdf");
                });

        // Повторная доставка того же eventId — не создаёт второй документ метаданных
        rabbitTemplate.convertAndSend(RabbitConfig.EVENTS_EXCHANGE,
                RabbitConfig.EXPORT_PDF_REQUESTED_RK, event);

        await().atMost(java.time.Duration.ofSeconds(15))
                .untilAsserted(() -> {
                    assertThat(repository.findByEventId(eventId.toString())).isPresent();
                    long count = mongoTemplate.getCollection(bucket[0])
                            .countDocuments(new Document("metadata.eventId", eventId.toString()));
                    assertThat(count).isEqualTo(1);
                });
    }
}
