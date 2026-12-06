
package com.newgen.loan;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/utilities")
public class OverdueReviewController {

    private final OverdueReviewService overdueReviewService;

    public OverdueReviewController(
            OverdueReviewService overdueReviewService) {
        this.overdueReviewService = overdueReviewService;
    }

    @PostMapping("/overdue-review/run")
    public ResponseEntity<Map<String, Object>> runOverdueReview() {

        Map<String, Object> result =
                overdueReviewService.runOverdueReview();

        return ResponseEntity.ok(result);
    }
}
