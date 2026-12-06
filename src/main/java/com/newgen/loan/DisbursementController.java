
package com.newgen.loan;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/disbursements")
public class DisbursementController {

    private final DisbursementService disbursementService;

    public DisbursementController(
            DisbursementService disbursementService) {
        this.disbursementService = disbursementService;
    }

    @PostMapping("/{applicationId}")
    public ResponseEntity<Map<String, Object>> disburseLoan(
            @PathVariable Long applicationId) {

        Map<String, Object> result =
                disbursementService.disburseLoan(applicationId);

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
