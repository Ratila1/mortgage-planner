package dev.nosurprise.pdf.publisher;

import dev.nosurprise.common.event.PdfReady;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Публикация события pdf.ready в topic-exchange domain.events после успешного
 * сохранения PDF в GridFS (§11 плана: pdf-service генерирует и сохраняет →
 * pdf.ready с pdfId → инициатор забирает файл по pdfId).
 */
@Component
public class PdfReadyPublisher {

    public static final String EVENTS_EXCHANGE = "domain.events";
    public static final String PDF_READY_RK = "pdf.ready";

    private final RabbitTemplate rabbitTemplate;

    public PdfReadyPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(PdfReady event) {
        rabbitTemplate.convertAndSend(EVENTS_EXCHANGE, PDF_READY_RK, event);
    }
}
