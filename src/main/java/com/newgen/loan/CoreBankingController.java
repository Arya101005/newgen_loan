
package com.newgen.loan;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/core-banking")
public class CoreBankingController {

    private final JdbcTemplate jdbcTemplate;

    public CoreBankingController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/events")
    public Map<String, Object> getCoreBankingEvents() {

        String sql = """
            SELECT
                oe.event_id,
                oe.application_id,
                la.application_number,
                c.name AS customer_name,
                oe.event_type,
                oe.status AS event_status,
                oe.retry_count,
                oe.created_at,
                oe.processed_at,
                oe.next_attempt_at,
                oe.error_message,
                d.reference AS disbursement_reference,
                d.amount AS disbursed_amount,
                d.disbursed_at,
                cb.core_id,
                la.status AS application_status
            FROM outbox_event oe
            JOIN loan_application la
                ON la.application_id = oe.application_id
            JOIN customer c
                ON c.customer_id = la.customer_id
            LEFT JOIN disbursement d
                ON d.application_id = la.application_id
            LEFT JOIN ng_core_banking cb
                ON cb.application_id = la.application_id
            ORDER BY oe.created_at DESC
            """;

        List<Map<String, Object>> events =
                jdbcTemplate.queryForList(sql);

        Map<String, Object> response = new HashMap<>();
        response.put("totalEvents", events.size());
        response.put("events", events);

        return response;
    }
}
