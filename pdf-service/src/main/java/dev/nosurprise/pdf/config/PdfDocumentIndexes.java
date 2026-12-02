package dev.nosurprise.pdf.config;

import dev.nosurprise.pdf.domain.PdfDocument;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

/**
 * Индексы коллекции {@code pdf_documents} (§хранение pdf-service).
 * Уникальный индекс по eventId гарантирует идемпотентность: повторная доставка
 * одного события export.pdf.requested не создаёт второй документ метаданных.
 * Индексы ускоряют выборку документов владельца и сценария.
 */
@Configuration
public class PdfDocumentIndexes {

    @Bean(name = "pdfDocumentIndexesInitializer")
    InitializingBean pdfDocumentIndexes(MongoTemplate mongoTemplate) {
        return () -> {
            IndexOperations ops = mongoTemplate.indexOps(PdfDocument.class);
            ops.createIndex(new Index()
                    .on("eventId", Sort.Direction.ASC)
                    .unique()
                    .named("event_id_unique_idx"));
            ops.createIndex(new Index()
                    .on("ownerType", Sort.Direction.ASC)
                    .on("ownerId", Sort.Direction.ASC)
                    .on("createdAt", Sort.Direction.DESC)
                    .named("owner_type_owner_id_created_at_idx"));
            ops.createIndex(new Index()
                    .on("ownerType", Sort.Direction.ASC)
                    .on("ownerId", Sort.Direction.ASC)
                    .on("dataRef", Sort.Direction.ASC)
                    .on("createdAt", Sort.Direction.DESC)
                    .named("owner_type_owner_id_data_ref_created_at_idx"));
        };
    }
}
