package dev.nosurprise.pdf.generator;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import dev.nosurprise.common.event.ExportPdfRequested;
import dev.nosurprise.common.event.PdfReady;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Генерация PDF через OpenPDF (§генерация pdf-service).
 */
@Component
public class PdfGenerator {

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss 'UTC'");

    /** Имя шрифта с поддержкой кириллицы (ресурс classpath). */
    private static final String FONT_PATH = "/fonts/DejaVuSans.ttf";

    /**
     * Генерирует PDF по событию экспорта.
     *
     * @param event событие export.pdf.requested из common-lib
     * @param scheduleRows строки графика в формате {@code [month, payment, principal, interest, earlyRepayment, balance]}
     * @return байты PDF
     */
    public byte[] generate(ExportPdfRequested event, List<Object[]> scheduleRows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writePdf(event, scheduleRows, out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("failed to generate PDF", ex);
        }
    }

    public void writePdf(ExportPdfRequested event, List<Object[]> scheduleRows, OutputStream out) {
        try {
            BaseFont baseFont = BaseFont.createFont(FONT_PATH, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            Font titleFont = new Font(baseFont, 16, Font.BOLD);
            Font normalFont = new Font(baseFont, 11);
            Font smallFont = new Font(baseFont, 9);

            Document document = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(document, out);
            document.open();

            Paragraph title = new Paragraph("Расчёт ипотеки", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Дата создания расчёта: " +
                    event.occurredAt().atZone(ZoneOffset.UTC).format(DATE_FORMATTER), normalFont));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Шаблон: " + event.template(), normalFont));
            document.add(new Paragraph("Владелец: " + event.ownerType() + " / " + event.ownerId(), normalFont));
            document.add(new Paragraph("Идентификатор запроса: " + event.eventId(), normalFont));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("График платежей", normalFont));
            if (scheduleRows == null || scheduleRows.isEmpty()) {
                document.add(new Paragraph("Нет данных графика", normalFont));
            } else {
                PdfPTable table = new PdfPTable(6);
                table.setWidthPercentage(100);
                addHeaderCell(table, "Месяц", smallFont);
                addHeaderCell(table, "Платёж", smallFont);
                addHeaderCell(table, "Основной долг", smallFont);
                addHeaderCell(table, "Проценты", smallFont);
                addHeaderCell(table, "Досрочно", smallFont);
                addHeaderCell(table, "Остаток", smallFont);

                for (Object[] row : scheduleRows) {
                    table.addCell(new Phrase(String.valueOf(row[0]), smallFont));
                    table.addCell(new Phrase(String.valueOf(row[1]), smallFont));
                    table.addCell(new Phrase(String.valueOf(row[2]), smallFont));
                    table.addCell(new Phrase(String.valueOf(row[3]), smallFont));
                    table.addCell(new Phrase(String.valueOf(row[4]), smallFont));
                    table.addCell(new Phrase(String.valueOf(row[5]), smallFont));
                }
                document.add(table);
            }

            document.close();
        } catch (Exception ex) {
            throw new IllegalStateException("failed to generate PDF", ex);
        }
    }

    private static void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        table.addCell(cell);
    }
}
