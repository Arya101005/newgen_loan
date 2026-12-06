
package com.newgen.loan;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final JdbcTemplate jdbcTemplate;

    public ReportController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // REPORT 1: Application Register
    @GetMapping("/applications")
    public List<Map<String, Object>> applicationRegister(
            @RequestParam(required = false) String product,
            @RequestParam(required = false) String status) {

        StringBuilder sql = new StringBuilder("""
                SELECT la.application_number,
                       c.name AS customer_name,
                       la.product,
                       la.requested_amount,
                       la.proposed_emi,
                       la.status,
                       la.submitted_at
                FROM loan_application la
                JOIN customer c
                  ON la.customer_id = c.customer_id
                WHERE 1 = 1
                """);

        List<Object> params = new ArrayList<>();

        if (product != null && !product.isBlank()) {
            sql.append(" AND la.product = ?");
            params.add(product.trim().toUpperCase());
        }

        if (status != null && !status.isBlank()) {
            sql.append(" AND la.status = ?");
            params.add(status.trim().toUpperCase());
        }

        sql.append(" ORDER BY la.created_at DESC");

        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    // REPORT 2: Product Pipeline
    @GetMapping("/product-pipeline")
    public List<Map<String, Object>> productPipeline() {

        return jdbcTemplate.queryForList(
                """
                SELECT product,
                       status,
                       COUNT(*) AS application_count,
                       SUM(requested_amount) AS total_requested_amount
                FROM loan_application
                GROUP BY product, status
                ORDER BY product, status
                """
        );
    }

    // REPORT 3: Branch and Product Summary
    @GetMapping("/branch-summary")
    public List<Map<String, Object>> branchSummary() {

        return jdbcTemplate.queryForList(
                """
                SELECT branch_code,
                       branch_name,
                       product,
                       COUNT(*) AS application_count,
                       SUM(requested_amount) AS total_requested_amount
                FROM loan_application
                GROUP BY branch_code, branch_name, product
                ORDER BY branch_name, product
                """
        );
    }

    // REPORT 4A: Daily Disbursement
    @GetMapping("/disbursements/daily")
    public List<Map<String, Object>> dailyDisbursements(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate) {

        return jdbcTemplate.queryForList(
                """
                SELECT DATE(disbursed_at) AS disbursement_date,
                       COUNT(*) AS disbursement_count,
                       SUM(amount) AS total_disbursed_amount
                FROM disbursement
                WHERE DATE(disbursed_at) BETWEEN ? AND ?
                GROUP BY DATE(disbursed_at)
                ORDER BY disbursement_date
                """,
                fromDate, toDate
        );
    }

    // REPORT 4B: Monthly Disbursement
    @GetMapping("/disbursements/monthly")
    public List<Map<String, Object>> monthlyDisbursements(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate) {

        return jdbcTemplate.queryForList(
                """
                SELECT YEAR(disbursed_at) AS year,
                       MONTH(disbursed_at) AS month,
                       COUNT(*) AS disbursement_count,
                       SUM(amount) AS total_disbursed_amount
                FROM disbursement
                WHERE DATE(disbursed_at) BETWEEN ? AND ?
                GROUP BY YEAR(disbursed_at), MONTH(disbursed_at)
                ORDER BY year, month
                """,
                fromDate, toDate
        );
    }

    // REPORT 4C: Quarterly Disbursement
    @GetMapping("/disbursements/quarterly")
    public List<Map<String, Object>> quarterlyDisbursements(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate) {

        return jdbcTemplate.queryForList(
                """
                SELECT YEAR(disbursed_at) AS year,
                       QUARTER(disbursed_at) AS quarter,
                       COUNT(*) AS disbursement_count,
                       SUM(amount) AS total_disbursed_amount
                FROM disbursement
                WHERE DATE(disbursed_at) BETWEEN ? AND ?
                GROUP BY YEAR(disbursed_at), QUARTER(disbursed_at)
                ORDER BY year, quarter
                """,
                fromDate, toDate
        );
    }

    // REPORT 4D: Branch-wise Disbursement
    @GetMapping("/disbursements/branch")
    public List<Map<String, Object>> branchDisbursements(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate) {

        return jdbcTemplate.queryForList(
                """
                SELECT la.branch_code,
                       la.branch_name,
                       COUNT(*) AS disbursement_count,
                       SUM(d.amount) AS total_disbursed_amount
                FROM disbursement d
                JOIN loan_application la
                  ON d.application_id = la.application_id
                WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
                GROUP BY la.branch_code, la.branch_name
                ORDER BY la.branch_name
                """,
                fromDate, toDate
        );
    }

    // REPORT 5: Overdue Reviews
    @GetMapping("/overdue-reviews")
    public List<Map<String, Object>> overdueReviews() {

        return jdbcTemplate.queryForList(
                """
                SELECT la.application_id,
                       la.application_number,
                       c.name AS customer_name,
                       la.requested_amount,
                       la.submitted_at,
                       DATEDIFF(
                           CURRENT_DATE,
                           DATE(la.submitted_at)
                       ) AS days_waiting
                FROM loan_application la
                JOIN customer c
                  ON la.customer_id = c.customer_id
                WHERE la.status = 'UNDER_REVIEW'
                  AND la.submitted_at IS NOT NULL
                  AND DATEDIFF(
                      CURRENT_DATE,
                      DATE(la.submitted_at)
                  ) > 2
                ORDER BY la.submitted_at
                """
        );
    }

    // REPORT 6A: Customers Without Any Disbursement
    @GetMapping("/customers-without-disbursement")
    public List<Map<String, Object>> customersWithoutDisbursement() {

        return jdbcTemplate.queryForList(
                """
                SELECT c.customer_id,
                       c.name AS customer_name,
                       COUNT(la.application_id) AS application_count
                FROM customer c
                JOIN loan_application la
                  ON c.customer_id = la.customer_id
                LEFT JOIN disbursement d
                  ON la.application_id = d.application_id
                GROUP BY c.customer_id, c.name
                HAVING COUNT(d.disbursement_id) = 0
                """
        );
    }

    // REPORT 6B: Repeat Applicants
    @GetMapping("/repeat-applicants")
    public List<Map<String, Object>> repeatApplicants() {

        return jdbcTemplate.queryForList(
                """
                SELECT c.customer_id,
                       c.name AS customer_name,
                       COUNT(la.application_id) AS application_count,
                       SUM(la.requested_amount) AS total_requested_amount
                FROM customer c
                JOIN loan_application la
                  ON c.customer_id = la.customer_id
                GROUP BY c.customer_id, c.name
                HAVING COUNT(la.application_id) > 1
                """
        );
    }
}
