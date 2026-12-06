
package com.newgen.loan;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class CreditReviewService {

    private final JdbcTemplate jdbcTemplate;

    public CreditReviewService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Map<String, Object> reviewApplication(
            Long applicationId,
            CreditReviewRequest request) {

        String oldStatus;

        try {
            oldStatus = jdbcTemplate.queryForObject(
                    """
                    SELECT status
                    FROM loan_application
                    WHERE application_id = ?
                    FOR UPDATE
                    """,
                    String.class,
                    applicationId
            );
        } catch (EmptyResultDataAccessException e) {
            throw new IllegalArgumentException(
                    "Loan application not found: " + applicationId
            );
        }

        if (!"UNDER_REVIEW".equals(oldStatus)) {
            throw new IllegalArgumentException(
                    "Application is not awaiting credit review"
            );
        }

        String newStatus = request.decision().equals("APPROVE")
                ? "APPROVED"
                : "REJECTED";

        // Update application status and reviewer details.
        jdbcTemplate.update(
                """
                UPDATE loan_application
                SET status = ?,
                    reviewer_code = ?,
                    decided_at = CURRENT_TIMESTAMP,
                    decision_reason = ?
                WHERE application_id = ?
                """,
                newStatus,
                request.reviewerCode(),
                request.decisionReason(),
                applicationId
        );

        // Record the decision with the required timestamp.
        jdbcTemplate.update(
                """
                INSERT INTO application_history
                (application_id, action, old_status, new_status,
                 performed_by, performed_at, remarks)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?)
                """,
                applicationId,
                request.decision(),
                oldStatus,
                newStatus,
                request.reviewerCode(),
                request.decisionReason()
        );

        return Map.of(
                "applicationId", applicationId,
                "previousStatus", oldStatus,
                "newStatus", newStatus,
                "decision", request.decision(),
                "reviewerCode", request.reviewerCode(),
                "message", "Credit review completed successfully"
        );
    }
}
