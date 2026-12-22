package com.restaurant.backend.service;

import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.restaurant.backend.service.ReportService.ReportTable;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Renders ReportService tables as PDF (OpenPDF) and Excel (fastexcel).
 */
@Service
public class ReportFileService {

    private final ReportService reportService;

    public ReportFileService(ReportService reportService) {
        this.reportService = reportService;
    }

    public byte[] salesPdf(LocalDate from, LocalDate to) {
        return toPdf(reportService.salesReport(from, to));
    }

    public byte[] inventoryPdf() {
        return toPdf(reportService.inventoryReport());
    }

    public byte[] payrollPdf(String month) {
        return toPdf(reportService.payrollReport(month));
    }

    public byte[] attendancePdf(Long employeeId, String month) {
        return toPdf(reportService.attendanceReport(employeeId, month));
    }

    public byte[] salesExcel(LocalDate from, LocalDate to) {
        return toExcel(reportService.salesReport(from, to));
    }

    public byte[] inventoryExcel() {
        return toExcel(reportService.inventoryReport());
    }

    public byte[] payrollExcel(String month) {
        return toExcel(reportService.payrollReport(month));
    }

    public byte[] attendanceExcel(Long employeeId, String month) {
        return toExcel(reportService.attendanceReport(employeeId, month));
    }

    private byte[] toPdf(ReportTable table) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 24, 24, 24, 24);
        PdfWriter.getInstance(document, output);
        document.open();
        document.add(new Paragraph(table.title(),
                new Font(Font.HELVETICA, 14, Font.BOLD)));
        document.add(new Paragraph("Generated " + LocalDateTime.now(),
                new Font(Font.HELVETICA, 7, Font.NORMAL, Color.GRAY)));

        PdfPTable pdfTable = new PdfPTable(table.headers().size());
        pdfTable.setWidthPercentage(100);
        pdfTable.setSpacingBefore(10);
        for (String header : table.headers()) {
            PdfPCell cell = new PdfPCell(new Phrase(header,
                    new Font(Font.HELVETICA, 8, Font.BOLD, Color.WHITE)));
            cell.setBackgroundColor(new Color(31, 41, 55));
            cell.setPadding(3);
            pdfTable.addCell(cell);
        }
        boolean alternate = false;
        for (List<Object> row : table.rows()) {
            for (Object value : row) {
                PdfPCell cell = new PdfPCell(new Phrase(
                        value == null ? "" : String.valueOf(value),
                        new Font(Font.HELVETICA, 7)));
                cell.setPadding(2);
                if (alternate) {
                    cell.setBackgroundColor(new Color(245, 245, 244));
                }
                pdfTable.addCell(cell);
            }
            alternate = !alternate;
        }
        document.add(pdfTable);
        document.close();
        return output.toByteArray();
    }

    private byte[] toExcel(ReportTable table) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (Workbook workbook = new Workbook(output, "RestEaz", "1.0")) {
            Worksheet sheet = workbook.newWorksheet(table.sheetName());
            for (int column = 0; column < table.headers().size(); column++) {
                sheet.value(0, column, table.headers().get(column));
                sheet.style(0, column).bold().fillColor("1F2937").fontColor("FFFFFF");
                sheet.width(column, 18);
            }
            int rowIndex = 1;
            for (List<Object> row : table.rows()) {
                for (int column = 0; column < row.size(); column++) {
                    Object value = row.get(column);
                    if (value instanceof Number number) {
                        sheet.value(rowIndex, column, number.doubleValue());
                    } else if (value instanceof Boolean flag) {
                        sheet.value(rowIndex, column, flag);
                    } else {
                        sheet.value(rowIndex, column, value == null ? "" : String.valueOf(value));
                    }
                }
                rowIndex++;
            }
            sheet.freezePane(0, 1);
            workbook.finish();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not generate the Excel report", exception);
        }
        return output.toByteArray();
    }
}
