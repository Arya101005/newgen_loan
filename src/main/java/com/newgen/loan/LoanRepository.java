
package com.newgen.loan;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Repository
public class LoanRepository {

    private final JdbcTemplate jdbcTemplate;

    public LoanRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ---------------- DASHBOARD METHODS ----------------

    public int getTotalApplications() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM loan_application",
                Integer.class
        );
    }

    public int getUnderReviewCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM loan_application WHERE status = 'UNDER_REVIEW'",
                Integer.class
        );
    }

    // Includes applications that were approved
    // and subsequently progressed to disbursement or EXIT.
    public int getApprovedCount() {
        return jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM loan_application
                WHERE status IN (
                    'APPROVED',
                    'DISBURSED',
                    'CORE_BANKING_PUSH',
                    'EXIT'
                )
                """,
                Integer.class
        );
    }

    // Counts actual disbursement transactions,
    // regardless of the application's current status.
    public int getDisbursedCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM disbursement",
                Integer.class
        );
    }

    public List<Map<String, Object>> getRecentApplications() {
        String sql = """
                SELECT
                    la.application_number AS applicationNumber,
                    c.name AS customerName,
                    la.product AS product,
                    la.requested_amount AS amount,
                    la.status AS status
                FROM loan_application la
                JOIN customer c
                    ON la.customer_id = c.customer_id
                ORDER BY la.created_at DESC
                LIMIT 5
                """;

        return jdbcTemplate.queryForList(sql);
    }

    public List<Map<String, Object>> getAllApplications() {
        String sql = """
                SELECT
                    la.application_number AS applicationNumber,
                    c.name AS customerName,
                    c.mobile AS mobile,
                    la.product AS product,
                    la.requested_amount AS amount,
                    la.tenure_months AS tenure,
                    la.status AS status,
                    la.created_at AS createdAt
                FROM loan_application la
                JOIN customer c
                    ON la.customer_id = c.customer_id
                ORDER BY la.created_at DESC
                """;

        return jdbcTemplate.queryForList(sql);
    }

    // ---------------- CUSTOMER METHODS ----------------

    public Long findCustomerIdByMobile(String mobile) {
        List<Long> results = jdbcTemplate.query(
                "SELECT customer_id FROM customer WHERE mobile = ?",
                (rs, rowNum) -> rs.getLong("customer_id"),
                mobile
        );

        return results.isEmpty() ? null : results.get(0);
    }

    public Long insertCustomer(
            String name,
            LocalDate dateOfBirth,
            String mobile
    ) {
        String sql = """
                INSERT INTO customer (name, date_of_birth, mobile)
                VALUES (?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    sql,
                    Statement.RETURN_GENERATED_KEYS
            );

            ps.setString(1, name);
            ps.setDate(2, java.sql.Date.valueOf(dateOfBirth));
            ps.setString(3, mobile);

            return ps;
        }, keyHolder);

        return keyHolder.getKey().longValue();
    }

    public List<Map<String, Object>> getAllCustomers(String search) {

        String sql = """
                SELECT
                    customer_id AS customerId,
                    name,
                    date_of_birth AS dateOfBirth,
                    mobile
                FROM customer
                WHERE (
                    ? IS NULL
                    OR CAST(customer_id AS CHAR) LIKE ?
                    OR LOWER(name) LIKE LOWER(?)
                    OR mobile LIKE ?
                )
                ORDER BY customer_id DESC
                """;

        String searchPattern =
                search == null || search.isBlank()
                        ? null
                        : "%" + search.trim() + "%";

        return jdbcTemplate.queryForList(
                sql,
                searchPattern,
                searchPattern,
                searchPattern,
                searchPattern
        );
    }

    public Map<String, Object> getCustomerById(Long customerId) {

        String sql = """
                SELECT
                    customer_id AS customerId,
                    name,
                    date_of_birth AS dateOfBirth,
                    mobile
                FROM customer
                WHERE customer_id = ?
                """;

        List<Map<String, Object>> results =
                jdbcTemplate.queryForList(sql, customerId);

        return results.isEmpty() ? null : results.get(0);
    }

    // ---------------- PRODUCT RULES ----------------

    public Map<String, Object> getProductRules(String product) {
        String sql = """
                SELECT *
                FROM product_rules
                WHERE product = ?
                  AND active = 1
                """;

        return jdbcTemplate.queryForMap(sql, product);
    }

    // ---------------- LOAN APPLICATION METHODS ----------------

    public Long insertLoanApplication(
            String applicationNumber,
            Long customerId,
            String product,
            BigDecimal requestedAmount,
            int tenureMonths,
            BigDecimal monthlyIncome,
            BigDecimal existingObligations,
            BigDecimal interestRate,
            BigDecimal proposedEmi,
            BigDecimal foir,
            boolean eligible,
            String eligibilityReasons,
            String status
    ) {
        String sql = """
                INSERT INTO loan_application (
                    application_number,
                    customer_id,
                    product,
                    requested_amount,
                    tenure_months,
                    monthly_income,
                    existing_monthly_obligations,
                    annual_interest_rate,
                    proposed_emi,
                    foir_percentage,
                    eligible,
                    eligibility_reasons,
                    status,
                    submitted_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        CASE WHEN ? = 'DRAFT' THEN NULL ELSE NOW() END)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    sql,
                    Statement.RETURN_GENERATED_KEYS
            );

            ps.setString(1, applicationNumber);
            ps.setLong(2, customerId);
            ps.setString(3, product);
            ps.setBigDecimal(4, requestedAmount);
            ps.setInt(5, tenureMonths);
            ps.setBigDecimal(6, monthlyIncome);
            ps.setBigDecimal(7, existingObligations);
            ps.setBigDecimal(8, interestRate);
            ps.setBigDecimal(9, proposedEmi);
            ps.setBigDecimal(10, foir);
            ps.setBoolean(11, eligible);
            ps.setString(12, eligibilityReasons);
            ps.setString(13, status);
            ps.setString(14, status);

            return ps;
        }, keyHolder);

        return keyHolder.getKey().longValue();
    }

    // ---------------- APPLICATION HISTORY ----------------

    public void insertApplicationHistory(
            Long applicationId,
            String action,
            String oldStatus,
            String newStatus,
            String performedBy,
            String remarks
    ) {
        String sql = """
                INSERT INTO application_history (
                    application_id,
                    action,
                    old_status,
                    new_status,
                    performed_by,
                    performed_at,
                    remarks
                )
                VALUES (?, ?, ?, ?, ?, NOW(), ?)
                """;

        jdbcTemplate.update(
                sql,
                applicationId,
                action,
                oldStatus,
                newStatus,
                performedBy,
                remarks
        );
    }
}
