
package com.newgen.loan;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class OverdueReportController {

    private final JdbcTemplate jdbcTemplate;

    public OverdueReportController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/overdue-applications/export")
    public ResponseEntity<byte[]> exportPendingReviews() {

        List<Map<String, Object>> applications =
                jdbcTemplate.queryForList(
                """
                SELECT la.application_id,
                       la.application_number,
                       c.name AS customer_name,
                       la.product,
                       la.requested_amount,
                       la.submitted_at,
                       DATEDIFF(
                           CURRENT_DATE,
                           DATE(la.submitted_at)
                       ) AS days_pending,
                       CASE
                           WHEN DATEDIFF(
                               CURRENT_DATE,
                               DATE(la.submitted_at)
                           ) > 2 THEN 'Yes'
                           ELSE 'No'
                       END AS overdue_flag
                FROM loan_application la
                JOIN customer c
                  ON la.customer_id = c.customer_id
                WHERE la.status = 'UNDER_REVIEW'
                  AND la.submitted_at IS NOT NULL
                ORDER BY la.submitted_at ASC
                """
        );

        StringBuilder csv = new StringBuilder();

        csv.append(
                "Application ID,Application Number,Customer Name,"
                + "Product,Requested Amount,Submitted At,"
                + "Days Pending,OverdueFlag\n"
        );

        for (Map<String, Object> app : applications) {

            csv.append(app.get("application_id")).append(",");
            csv.append(escapeCsv(app.get("application_number"))).append(",");
            csv.append(escapeCsv(app.get("customer_name"))).append(",");
            csv.append(escapeCsv(app.get("product"))).append(",");
            csv.append(app.get("requested_amount")).append(",");
            csv.append(escapeCsv(app.get("submitted_at"))).append(",");
            csv.append(app.get("days_pending")).append(",");
            csv.append(app.get("overdue_flag")).append("\n");
        }

        byte[] file = csv.toString().getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=pending_reviews.csv"
                )
                .contentType(MediaType.parseMediaType("text/csv"))
                .contentLength(file.length)
                .body(file);
    }

    private String escapeCsv(Object value) {

        if (value == null) {
            return "\"\"";
        }

        String text = value.toString().replace("\"", "\"\"");

        return "\"" + text + "\"";
    }
}
