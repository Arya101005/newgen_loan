
package com.newgen.loan;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/credit-review")
public class CreditReviewController {

    private final CreditReviewService creditReviewService;

    public CreditReviewController(
            CreditReviewService creditReviewService) {
        this.creditReviewService = creditReviewService;
    }

    @PostMapping("/{applicationId}")
    public ResponseEntity<Map<String, Object>> reviewApplication(
            @PathVariable Long applicationId,
            @Valid @RequestBody CreditReviewRequest request) {

        Map<String, Object> result =
                creditReviewService.reviewApplication(
                        applicationId, request);

        return ResponseEntity.ok(result);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(
            IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of("error", exception.getMessage())
        );
    }
}
