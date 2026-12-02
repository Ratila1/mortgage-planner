package dev.nosurprise.loan.contract;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PdfContractRendererTest {

    @Test
    void rendersCyrillicContractPdf() {
        ContractData data = new ContractData(
                UUID.randomUUID(), "Микрозайм", "Иванов", "Иван", "Иванович",
                "+375291234567", new BigDecimal("500.00"), 14, new BigDecimal("0.01"),
                new BigDecimal("70.00"), new BigDecimal("10.00"), new BigDecimal("580.00"),
                Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-02T10:00:00Z"));

        byte[] pdf = new PdfContractRenderer().render(data);

        assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
