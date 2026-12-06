package com.newgen.loan;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Read-only view of the audit trail that the application already writes
// on every status transition.
@RestController
@RequestMapping("/api/applications")
public class ApplicationHistoryController {

    private final JdbcTemplate jdbcTemplate;

    public ApplicationHistoryController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/{applicationId}/history")
    public ResponseEntity<Map<String, Object>> getHistory(
            @PathVariable Long applicationId) {

        Integer applicationCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM loan_application WHERE application_id = ?",
                Integer.class,
                applicationId
        );

        if (applicationCount == null || applicationCount == 0) {
            return ResponseEntity.notFound().build();
        }

        List<Map<String, Object>> entries = jdbcTemplate.query(
                """
                SELECT history_id,
                       action,
                       old_status,
                       new_status,
                       performed_by,
                       performed_at,
                       remarks
                FROM application_history
                WHERE application_id = ?
                ORDER BY performed_at, history_id
                """,
                (rs, rowNum) -> {
                    Map<String, Object> entry = new LinkedHashMap<>();

                    entry.put("historyId", rs.getLong("history_id"));
                    entry.put("action", rs.getString("action"));
                    entry.put("previousStatus", rs.getString("old_status"));
                    entry.put("newStatus", rs.getString("new_status"));
                    entry.put("performedBy", rs.getString("performed_by"));
                    entry.put("performedAt", rs.getTimestamp("performed_at"));
                    entry.put("remarks", rs.getString("remarks"));

                    return entry;
                },
                applicationId
        );

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("applicationId", applicationId);
        response.put("totalEntries", entries.size());
        response.put("history", entries);

        return ResponseEntity.ok(response);
    }
}
