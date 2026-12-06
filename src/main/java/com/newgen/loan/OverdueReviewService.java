
package com.newgen.loan;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class OverdueReviewService {

    private final JdbcTemplate jdbcTemplate;

    public OverdueReviewService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(cron = "0 0 8 * * *")
    @Transactional
    public Map<String, Object> runOverdueReview() {

        // Create a utility execution record
        jdbcTemplate.update("""
            INSERT INTO utility_run
            (utility_name, started_at, result,
             applications_processed, alerts_created)
            VALUES ('OVERDUE_REVIEW', CURRENT_TIMESTAMP,
                    'RUNNING', 0, 0)
        """);

        Long runId = jdbcTemplate.queryForObject(
            "SELECT LAST_INSERT_ID()", Long.class
        );

        // Count applications pending for more than 2 days
        Integer processed = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM loan_application
            WHERE status = 'UNDER_REVIEW'
              AND submitted_at IS NOT NULL
              AND DATEDIFF(CURRENT_DATE, DATE(submitted_at)) > 2
        """, Integer.class);

        // Create alerts only when one does not already exist
        int alertsCreated = jdbcTemplate.update("""
            INSERT INTO system_alerts
            (application_id, alert_type, created_at)
            SELECT la.application_id,
                   'REVIEW_OVERDUE',
                   CURRENT_TIMESTAMP
            FROM loan_application la
            WHERE la.status = 'UNDER_REVIEW'
              AND la.submitted_at IS NOT NULL
              AND DATEDIFF(CURRENT_DATE, DATE(la.submitted_at)) > 2
              AND NOT EXISTS (
                  SELECT 1
                  FROM system_alerts sa
                  WHERE sa.application_id = la.application_id
                    AND sa.alert_type = 'REVIEW_OVERDUE'
              )
        """);

        // Mark the utility execution as successful
        jdbcTemplate.update("""
            UPDATE utility_run
            SET completed_at = CURRENT_TIMESTAMP,
                result = 'SUCCESS',
                applications_processed = ?,
                alerts_created = ?
            WHERE run_id = ?
        """,
            processed == null ? 0 : processed,
            alertsCreated,
            runId
        );

        return Map.of(
            "runId", runId,
            "utility", "OVERDUE_REVIEW",
            "result", "SUCCESS",
            "applicationsProcessed", processed == null ? 0 : processed,
            "alertsCreated", alertsCreated,
            "message", "Overdue review completed successfully"
        );
    }
}
