
package com.newgen.loan;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class DisbursementService {

    private final JdbcTemplate jdbcTemplate;

    public DisbursementService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Map<String, Object> disburseLoan(Long applicationId) {

        // Lock the application to prevent simultaneous disbursements.
        Map<String, Object> application;

        try {
            application = jdbcTemplate.queryForMap(
                    """
                    SELECT la.application_id,
                           la.application_number,
                           la.status,
                           la.requested_amount,
                           la.customer_id,
                           c.name AS customer_name
                    FROM loan_application la
                    JOIN customer c
                      ON la.customer_id = c.customer_id
                    WHERE la.application_id = ?
                    FOR UPDATE
                    """,
                    applicationId
            );
        } catch (EmptyResultDataAccessException e) {
            throw new IllegalArgumentException(
                    "Loan application not found: " + applicationId
            );
        }

        String currentStatus = (String) application.get("status");

        if (!"APPROVED".equals(currentStatus)) {
            throw new IllegalArgumentException(
                    "Only APPROVED applications can be disbursed"
            );
        }

        // The assignment requires the full approved amount.
        BigDecimal amount =
                (BigDecimal) application.get("requested_amount");

        // Generate a unique disbursement reference.
        String reference = "NG-DISB-" +
                UUID.randomUUID().toString().replace("-", "")
                        .substring(0, 16).toUpperCase();

        Timestamp disbursedAt =
                Timestamp.valueOf(LocalDateTime.now());

        // 1. Insert the disbursement record.
        jdbcTemplate.update(
                """
                INSERT INTO disbursement
                (application_id, reference, amount, disbursed_at)
                VALUES (?, ?, ?, ?)
                """,
                applicationId,
                reference,
                amount,
                disbursedAt
        );

        // 2. Move application to DISBURSED.
        jdbcTemplate.update(
                """
                UPDATE loan_application
                SET status = 'DISBURSED'
                WHERE application_id = ?
                  AND status = 'APPROVED'
                """,
                applicationId
        );

        // 3. Record the status transition.
        jdbcTemplate.update(
                """
                INSERT INTO application_history
                (application_id, action, old_status, new_status,
                 performed_by, performed_at, remarks)
                VALUES (?, 'DISBURSE', 'APPROVED', 'DISBURSED',
                        'SYSTEM', CURRENT_TIMESTAMP, ?)
                """,
                applicationId,
                "Loan disbursed successfully. Reference: " + reference
        );

        // 4. Create an event for the Core Banking utility.
        jdbcTemplate.update(
                """
                INSERT INTO outbox_event
                (application_id, event_type, payload, status,
                 retry_count, created_at, next_attempt_at)
                VALUES (?, 'CORE_BANKING_PUSH',
                        JSON_OBJECT('applicationId', ?),
                        'PENDING', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """,
                applicationId,
                applicationId
        );

        // 5. Park the application in CORE_BANKING_PUSH while the Core
        // Banking event is still pending. A failed push leaves it here so
        // the existing retry loop keeps working on the same application.
        jdbcTemplate.update(
                """
                UPDATE loan_application
                SET status = 'CORE_BANKING_PUSH'
                WHERE application_id = ?
                  AND status = 'DISBURSED'
                """,
                applicationId
        );

        jdbcTemplate.update(
                """
                INSERT INTO application_history
                (application_id, action, old_status, new_status,
                 performed_by, performed_at, remarks)
                VALUES (?, 'CORE_BANKING_PUSH', 'DISBURSED',
                        'CORE_BANKING_PUSH', 'SYSTEM', CURRENT_TIMESTAMP, ?)
                """,
                applicationId,
                "Awaiting Core Banking push"
        );

        // 6. Return disbursement confirmation.
        return Map.of(
                "applicationId", applicationId,
                "applicationNumber",
                application.get("application_number"),
                "customerName", application.get("customer_name"),
                "disbursedAmount", amount,
                "reference", reference,
                "disbursedAt", disbursedAt,
                "status", "CORE_BANKING_PUSH",
                "coreBankingEvent", "PENDING",
                "message", "Loan disbursed successfully"
        );
    }
}
