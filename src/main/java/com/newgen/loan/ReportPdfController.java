package com.newgen.loan;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Server-side PDF export. Reuses the queries that already back the
// report endpoints, so the PDF always matches what the UI shows.
@RestController
@RequestMapping("/api/reports")
public class ReportPdfController {

    private static final DateTimeFormatter DISPLAY_STAMP =
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private final ReportController reportController;

    public ReportPdfController(ReportController reportController) {
        this.reportController = reportController;
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam String report,
            @RequestParam(required = false) String product,
            @RequestParam(required = false) String status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) throws DocumentException {

        LocalDate rangeStart = fromDate != null
                ? fromDate
                : LocalDate.now().withDayOfYear(1);

        LocalDate rangeEnd = toDate != null
                ? toDate
                : LocalDate.now();

        String title;
        List<Map<String, Object>> rows;

        switch (report) {
            case "applications" -> {
                title = "Application Register";
                rows = reportController.applicationRegister(product, status);
            }
            case "product-pipeline" -> {
                title = "Product Pipeline";
                rows = reportController.productPipeline();
            }
            case "branch-summary" -> {
                title = "Branch and Product Summary";
                rows = reportController.branchSummary();
            }
            case "daily-disbursements" -> {
                title = "Daily Disbursements";
                rows = reportController.dailyDisbursements(rangeStart, rangeEnd);
            }
            case "monthly-disbursements" -> {
                title = "Monthly Disbursements";
                rows = reportController.monthlyDisbursements(rangeStart, rangeEnd);
            }
            case "quarterly-disbursements" -> {
                title = "Quarterly Disbursements";
                rows = reportController.quarterlyDisbursements(rangeStart, rangeEnd);
            }
            case "branch-disbursements" -> {
                title = "Branch-wise Disbursements";
                rows = reportController.branchDisbursements(rangeStart, rangeEnd);
            }
            case "overdue-reviews" -> {
                title = "Overdue Reviews";
                rows = reportController.overdueReviews();
            }
            case "customers-without-disbursement" -> {
                title = "Customers Without Disbursement";
                rows = reportController.customersWithoutDisbursement();
            }
            case "repeat-applicants" -> {
                title = "Repeat Applicants";
                rows = reportController.repeatApplicants();
            }
            default -> throw new IllegalArgumentException(
                    "Unknown report: " + report
            );
        }

        byte[] pdf = render(title, rows, rangeStart, rangeEnd);

        String fileName = report.replace('-', '_')
                + "_" + LocalDate.now() + ".pdf";

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + fileName
                )
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(pdf.length)
                .body(pdf);
    }

    private byte[] render(
            String title,
            List<Map<String, Object>> rows,
            LocalDate rangeStart,
            LocalDate rangeEnd
    ) throws DocumentException {

        Document document = new Document(
                PageSize.A4.rotate(), 28, 28, 34, 34
        );

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        PdfWriter writer = PdfWriter.getInstance(document, output);
        writer.setPageEvent(new PageFooter());

        document.open();

        Font systemFont =
                FontFactory.getFont(FontFactory.HELVETICA, 9);
        Font titleFont =
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
        Font metaFont =
                FontFactory.getFont(FontFactory.HELVETICA, 9);
        Font headFont =
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);
        Font cellFont =
                FontFactory.getFont(FontFactory.HELVETICA, 7);

        document.add(new Paragraph(
                "NewGen Loan Origination System", systemFont
        ));

        document.add(new Paragraph(title, titleFont));

        String meta = "Generated: "
                + LocalDateTime.now().format(DISPLAY_STAMP)
                + "     Records: " + rows.size();

        if (rangeStart != null && rangeEnd != null) {
            meta += "     Period: " + rangeStart + " to " + rangeEnd;
        }

        document.add(new Paragraph(meta, metaFont));
        document.add(new Paragraph(" "));

        if (rows.isEmpty()) {
            document.add(new Paragraph(
                    "No records found for this report.", cellFont
            ));
        } else {
            List<String> columns =
                    new ArrayList<>(rows.get(0).keySet());

            PdfPTable table = new PdfPTable(columns.size());

            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            table.setSplitLate(false);

            for (String column : columns) {
                PdfPCell header = new PdfPCell(new Phrase(
                        column.replace('_', ' '), headFont
                ));

                header.setBackgroundColor(new Color(226, 232, 240));
                header.setPadding(4);

                table.addCell(header);
            }

            for (Map<String, Object> row : rows) {
                for (String column : columns) {
                    PdfPCell cell = new PdfPCell(new Phrase(
                            format(row.get(column)), cellFont
                    ));

                    cell.setPadding(4);

                    table.addCell(cell);
                }
            }

            document.add(table);
        }

        document.close();

        return output.toByteArray();
    }

    private String format(Object value) {

        if (value == null) {
            return "-";
        }

        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().format(DISPLAY_STAMP);
        }

        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }

        return String.valueOf(value);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(
            IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of("error", exception.getMessage())
        );
    }

    private static class PageFooter extends PdfPageEventHelper {

        private final Font font =
                FontFactory.getFont(FontFactory.HELVETICA, 7);

        @Override
        public void onEndPage(PdfWriter writer, Document document) {

            ColumnText.showTextAligned(
                    writer.getDirectContent(),
                    Element.ALIGN_RIGHT,
                    new Phrase("Page " + writer.getPageNumber(), font),
                    document.right(),
                    document.bottom() - 12,
                    0
            );
        }
    }
}
