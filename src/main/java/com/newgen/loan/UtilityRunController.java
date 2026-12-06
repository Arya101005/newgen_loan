package com.newgen.loan;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Read-only view of the background utility executions that
// OverdueReviewService records in the utility_run table.
@RestController
@RequestMapping("/api/utilities")
public class UtilityRunController {

    private final JdbcTemplate jdbcTemplate;

    public UtilityRunController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/runs")
    public Map<String, Object> getUtilityRuns(
            @RequestParam(required = false) Integer limit) {

        int maxRows = (limit == null || limit < 1 || limit > 200)
                ? 20
                : limit;

        List<Map<String, Object>> runs = jdbcTemplate.query(
                """
                SELECT run_id,
                       utility_name,
                       started_at,
                       completed_at,
                       result,
                       applications_processed,
                       alerts_created,
                       error_message
                FROM utility_run
                ORDER BY run_id DESC
                LIMIT ?
                """,
                (rs, rowNum) -> {
                    Map<String, Object> run = new LinkedHashMap<>();

                    run.put("runId", rs.getLong("run_id"));
                    run.put("utilityName", rs.getString("utility_name"));
                    run.put("startedAt", rs.getTimestamp("started_at"));
                    run.put("completedAt", rs.getTimestamp("completed_at"));
                    run.put("result", rs.getString("result"));
                    run.put("applicationsProcessed",
                            rs.getObject("applications_processed"));
                    run.put("alertsCreated", rs.getObject("alerts_created"));
                    run.put("errorMessage", rs.getString("error_message"));

                    return run;
                },
                maxRows
        );

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("totalRuns", runs.size());
        response.put("runs", runs);

        return response;
    }
}
