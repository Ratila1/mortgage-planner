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
import dev.nosurprise.pdf.client.ScenarioExportData;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Генерация PDF через OpenPDF (§генерация pdf-service).
 * Документ собирается из данных сценария, пришедших из mortgage-service.
 */
@Component
public class PdfGenerator {

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss 'UTC'");

    /** Имя шрифта с поддержкой кириллицы (ресурс classpath). */
    private static final String FONT_PATH = "/fonts/DejaVuSans.ttf";

    public byte[] generate(ExportPdfRequested event, ScenarioExportData data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writePdf(event, data, out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("failed to generate PDF", ex);
        }
    }

    public void writePdf(ExportPdfRequested event, ScenarioExportData data, OutputStream out) {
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

            document.add(new Paragraph("Входные параметры", normalFont));
            document.add(new Paragraph("Цена: " + value(data.price()), normalFont));
            document.add(new Paragraph("Первоначальный взнос: " + value(data.downPayment()), normalFont));
            document.add(new Paragraph("Сумма кредита: " + value(data.loanAmount()), normalFont));
            document.add(new Paragraph("Срок: " + data.termMonths() + " мес.", normalFont));
            document.add(new Paragraph("Ставка: " + value(data.annualRate()) + "%", normalFont));
            document.add(new Paragraph("Тип платежа: " + value(data.type()), normalFont));
            document.add(new Paragraph("Досрочные погашения: " + earlyRepaymentsText(data.earlyRepayments()), normalFont));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Результаты", normalFont));
            document.add(new Paragraph("Ежемесячный платёж: " + value(data.monthlyPayment()), normalFont));
            document.add(new Paragraph("Общая сумма выплат: " + value(data.totalPaid()), normalFont));
            document.add(new Paragraph("Переплата: " + value(data.overpayment()), normalFont));
            document.add(new Paragraph(" "));

            if (data.bankName() != null) {
                document.add(new Paragraph("Предложение банка: " + data.bankName() +
                        " (ставка " + value(data.rate()) + "%)", normalFont));
                document.add(new Paragraph(" "));
            }
            if (data.createdAt() != null) {
                document.add(new Paragraph("Сценарий создан: " + data.createdAt().atZone(ZoneOffset.UTC).format(DATE_FORMATTER), normalFont));
                document.add(new Paragraph(" "));
            }

            document.add(new Paragraph("График платежей", normalFont));
            List<ScenarioExportData.ScheduleRow> rows = data.schedule() == null ? List.of() : data.schedule();
            if (rows.isEmpty()) {
                document.add(new Paragraph("Нет данных графика", normalFont));
            } else {
                PdfPTable table = new PdfPTable(6);
                table.setWidthPercentage(100.0f);
                addHeaderCell(table, "Месяц", smallFont);
                addHeaderCell(table, "Платёж", smallFont);
                addHeaderCell(table, "Основной долг", smallFont);
                addHeaderCell(table, "Проценты", smallFont);
                addHeaderCell(table, "Досрочно", smallFont);
                addHeaderCell(table, "Остаток", smallFont);

                for (ScenarioExportData.ScheduleRow row : rows) {
                    table.addCell(new Phrase(String.valueOf(row.month()), smallFont));
                    table.addCell(new Phrase(row.payment(), smallFont));
                    table.addCell(new Phrase(row.principal(), smallFont));
                    table.addCell(new Phrase(row.interest(), smallFont));
                    table.addCell(new Phrase(row.earlyRepayment(), smallFont));
                    table.addCell(new Phrase(row.balance(), smallFont));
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

    private static String value(String value) {
        return value == null ? "0" : value;
    }

    private static String earlyRepaymentsText(List<ScenarioExportData.EarlyRepaymentRow> earlyRepayments) {
        if (earlyRepayments == null || earlyRepayments.isEmpty()) {
            return "нет";
        }
        return earlyRepayments.size() + " шт.";
    }
}
