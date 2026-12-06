
package com.newgen.loan;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

@Service
public class CoreBankingService {

    private final JdbcTemplate jdbcTemplate;

    public CoreBankingService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(fixedDelay = 10000)
    @Transactional
    public void processPendingEvents() {

        Map<String, Object> event;

        try {
            event = jdbcTemplate.queryForMap(
                    """
                    SELECT event_id, application_id, retry_count
                    FROM outbox_event
                    WHERE status IN ('PENDING', 'FAILED')
                      AND retry_count < 3
                      AND (next_attempt_at IS NULL
                           OR next_attempt_at <= CURRENT_TIMESTAMP)
                    ORDER BY event_id
                    LIMIT 1
                    FOR UPDATE SKIP LOCKED
                    """
            );
        } catch (EmptyResultDataAccessException e) {
            return;
        }

        Long eventId =
                ((Number) event.get("event_id")).longValue();

        Long applicationId =
                ((Number) event.get("application_id")).longValue();

        try {
            jdbcTemplate.update(
                    """
                    UPDATE outbox_event
                    SET status = 'PROCESSING'
                    WHERE event_id = ?
                    """,
                    eventId
            );

            Map<String, Object> details =
                    jdbcTemplate.queryForMap(
                    """
                    SELECT la.customer_id,
                           la.requested_amount,
                           c.name AS customer_name,
                           c.date_of_birth,
                           d.amount AS disbursed_amount,
                           d.disbursed_at
                    FROM loan_application la
                    JOIN customer c
                      ON la.customer_id = c.customer_id
                    JOIN disbursement d
                      ON la.application_id = d.application_id
                    WHERE la.application_id = ?
                      AND la.status = 'DISBURSED'
                    """,
                    applicationId
            );

            Integer existingRecords =
                    jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM ng_core_banking
                    WHERE application_id = ?
                    """,
                    Integer.class,
                    applicationId
            );

            if (existingRecords == null || existingRecords == 0) {

                // Convert the database date safely.
                // MySQL JDBC may return LocalDateTime or Timestamp.
                Object dateValue = details.get("disbursed_at");

                LocalDate disbursedDate =
                        LocalDate.parse(dateValue.toString().substring(0, 10));

                jdbcTemplate.update(
                        """
                        INSERT INTO ng_core_banking
                        (customer_id, application_id, customer_name,
                         date_of_birth, approved_amount, disbursed_amount,
                         disbursed_date, pushed_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                        """,
                        details.get("customer_id"),
                        applicationId,
                        details.get("customer_name"),
                        details.get("date_of_birth"),
                        details.get("requested_amount"),
                        details.get("disbursed_amount"),
                        disbursedDate
                );
            }

            // Advance the application through the Core Banking stage:
            // DISBURSED -> CORE_BANKING_PUSH -> EXIT.
            // Both transitions run inside this transaction, so an application
            // can never be left resting in the intermediate state.
            int pushed = jdbcTemplate.update(
                    """
                    UPDATE loan_application
                    SET status = 'CORE_BANKING_PUSH'
                    WHERE application_id = ?
                      AND status = 'DISBURSED'
                    """,
                    applicationId
            );

            if (pushed == 1) {

                jdbcTemplate.update(
                        """
                        INSERT INTO application_history
                        (application_id, action, old_status, new_status,
                         performed_by, performed_at, remarks)
                        VALUES (?, 'CORE_BANKING_PUSH', 'DISBURSED',
                                'CORE_BANKING_PUSH', 'SYSTEM',
                                CURRENT_TIMESTAMP, ?)
                        """,
                        applicationId,
                        "Core Banking record created successfully"
                );

                jdbcTemplate.update(
                        """
                        UPDATE loan_application
                        SET status = 'EXIT'
                        WHERE application_id = ?
                          AND status = 'CORE_BANKING_PUSH'
                        """,
                        applicationId
                );

                jdbcTemplate.update(
                        """
                        INSERT INTO application_history
                        (application_id, action, old_status, new_status,
                         performed_by, performed_at, remarks)
                        VALUES (?, 'EXIT', 'CORE_BANKING_PUSH',
                                'EXIT', 'SYSTEM', CURRENT_TIMESTAMP, ?)
                        """,
                        applicationId,
                        "Application closed after successful Core Banking push"
                );
            }

            jdbcTemplate.update(
                    """
                    UPDATE outbox_event
                    SET status = 'SUCCESS',
                        processed_at = CURRENT_TIMESTAMP,
                        error_message = NULL
                    WHERE event_id = ?
                    """,
                    eventId
            );

            System.out.println(
                    "Core Banking push successful for application: "
                            + applicationId
            );

        } catch (Exception e) {

            jdbcTemplate.update(
                    """
                    UPDATE outbox_event
                    SET status = 'FAILED',
                        retry_count = retry_count + 1,
                        next_attempt_at =
                            DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 1 MINUTE),
                        error_message = ?
                    WHERE event_id = ?
                    """,
                    e.getMessage() == null
                            ? "Unknown processing error"
                            : e.getMessage().substring(
                                    0, Math.min(e.getMessage().length(), 1000)),
                    eventId
            );

            System.err.println(
                    "Core Banking push failed for application: "
                            + applicationId + " - " + e.getMessage()
            );
        }
    }
}
