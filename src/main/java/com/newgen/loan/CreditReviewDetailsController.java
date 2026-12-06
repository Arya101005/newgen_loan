
package com.newgen.loan;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/credit-review")
public class CreditReviewDetailsController {

    private final JdbcTemplate jdbcTemplate;

    public CreditReviewDetailsController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Lookup using the database application ID
    @GetMapping("/{applicationId}/details")
    public ResponseEntity<Map<String, Object>> getById(
            @PathVariable Long applicationId) {

        return getDetails(
                "WHERE la.application_id = ?",
                applicationId
        );
    }

    // Lookup using the application number shown in the UI
    @GetMapping("/by-number/{applicationNumber}/details")
    public ResponseEntity<Map<String, Object>> getByApplicationNumber(
            @PathVariable String applicationNumber) {

        return getDetails(
                "WHERE la.application_number = ?",
                applicationNumber
        );
    }

    private ResponseEntity<Map<String, Object>> getDetails(
            String condition, Object value) {

        String sql = """
                SELECT
                    la.application_id,
                    la.application_number,
                    c.name AS customer_name,
                    la.product,
                    la.requested_amount,
                    la.tenure_months,
                    la.monthly_income,
                    la.existing_monthly_obligations,
                    la.annual_interest_rate,
                    la.proposed_emi,
                    la.foir_percentage,
                    la.eligible,
                    la.eligibility_reasons,
                    la.status
                FROM loan_application la
                JOIN customer c
                    ON c.customer_id = la.customer_id
                """ + condition;

        try {
            Map<String, Object> application = jdbcTemplate.queryForObject(
                    sql,
                    (rs, rowNum) -> {
                        Map<String, Object> result = new LinkedHashMap<>();

                        result.put("applicationId",
                                rs.getLong("application_id"));
                        result.put("applicationNumber",
                                rs.getString("application_number"));
                        result.put("customerName",
                                rs.getString("customer_name"));
                        result.put("product",
                                rs.getString("product"));
                        result.put("amount",
                                rs.getBigDecimal("requested_amount"));
                        result.put("tenure",
                                rs.getInt("tenure_months"));
                        result.put("monthlyIncome",
                                rs.getBigDecimal("monthly_income"));
                        result.put("existingMonthlyObligations",
                                rs.getBigDecimal("existing_monthly_obligations"));
                        result.put("annualInterestRate",
                                rs.getBigDecimal("annual_interest_rate"));
                        result.put("emi",
                                rs.getBigDecimal("proposed_emi"));
                        result.put("foir",
                                rs.getBigDecimal("foir_percentage"));
                        result.put("eligible",
                                rs.getBoolean("eligible"));
                        result.put("eligibilityReasons",
                                rs.getString("eligibility_reasons"));
                        result.put("status",
                                rs.getString("status"));

                        return result;
                    },
                    value
            );

            return ResponseEntity.ok(application);

        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found"
            );
        }
    }
}
