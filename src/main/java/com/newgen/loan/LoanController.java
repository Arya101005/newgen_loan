
package com.newgen.loan;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.Period;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LoanController {

    private final LoanRepository loanRepository;
    private final LoanService loanService;

    public LoanController(
            LoanRepository loanRepository,
            LoanService loanService) {

        this.loanRepository = loanRepository;
        this.loanService = loanService;
    }

    // ---------------- DASHBOARD APIs ----------------

    @GetMapping("/dashboard/summary")
    public Map<String, Object> getDashboardSummary() {

        Map<String, Object> summary = new HashMap<>();

        summary.put("totalApplications",
                loanRepository.getTotalApplications());

        summary.put("underReview",
                loanRepository.getUnderReviewCount());

        summary.put("approved",
                loanRepository.getApprovedCount());

        summary.put("disbursed",
                loanRepository.getDisbursedCount());

        summary.put("recentApplications",
                loanRepository.getRecentApplications());

        return summary;
    }

    @GetMapping("/dashboard/applications")
    public Map<String, Object> getAllApplications() {

        Map<String, Object> result = new HashMap<>();

        result.put("applications",
                loanRepository.getAllApplications());

        return result;
    }

    // ---------------- CUSTOMER APIs ----------------

    // List all customers or search by ID, name or mobile.
    @GetMapping("/customers")
    public Map<String, Object> getCustomers(
            @RequestParam(required = false) String search) {

        Map<String, Object> result = new HashMap<>();

        List<Map<String, Object>> customers =
                loanRepository.getAllCustomers(search);

        result.put("customers", customers);
        result.put("totalCustomers", customers.size());

        return result;
    }

    // Get one customer using customer ID.
    @GetMapping("/customers/{id}")
    public ResponseEntity<Map<String, Object>> getCustomerById(
            @PathVariable Long id) {

        Map<String, Object> customer =
                loanRepository.getCustomerById(id);

        if (customer == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(customer);
    }

    // Find an existing customer using their mobile number.
    // Used by the loan application form to prevent duplicate customers.
    @GetMapping("/customers/by-mobile/{mobile}")
    public ResponseEntity<Map<String, Object>> getCustomerByMobile(
            @PathVariable String mobile) {

        if (mobile == null || !mobile.matches("\\d{10}")) {
            throw new IllegalArgumentException(
                    "Mobile number must contain exactly 10 digits"
            );
        }

        Long customerId =
                loanRepository.findCustomerIdByMobile(mobile);

        Map<String, Object> result = new HashMap<>();

        if (customerId == null) {
            result.put("found", false);
            result.put("message", "No existing customer found");

            return ResponseEntity.ok(result);
        }

        Map<String, Object> customer =
                loanRepository.getCustomerById(customerId);

        result.put("found", true);
        result.put("customer", customer);
        result.put("message", "Existing customer found");

        return ResponseEntity.ok(result);
    }

    // Create a new customer.
    @PostMapping("/customers")
    public ResponseEntity<Map<String, Object>> createCustomer(
            @Valid @RequestBody CustomerRequest request) {

        LocalDate today = LocalDate.now();
        LocalDate dob = request.dateOfBirth();

        if (dob.isAfter(today)) {
            throw new IllegalArgumentException(
                    "Date of birth cannot be in the future"
            );
        }

        int age = Period.between(dob, today).getYears();

        if (age < 21 || age > 60) {
            throw new IllegalArgumentException(
                    "Customer age must be between 21 and 60 years"
            );
        }

        if (loanRepository.findCustomerIdByMobile(request.mobile()) != null) {
            throw new IllegalArgumentException(
                    "A customer with this mobile number already exists"
            );
        }

        Long customerId = loanRepository.insertCustomer(
                request.name().trim(),
                dob,
                request.mobile()
        );

        Map<String, Object> result = new HashMap<>();

        result.put("message", "Customer created successfully");
        result.put("customerId", customerId);
        result.put("name", request.name().trim());
        result.put("dateOfBirth", dob);
        result.put("mobile", request.mobile());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(result);
    }

    // ---------------- LOAN APPLICATION API ----------------

    @PostMapping("/applications")
    public ResponseEntity<Map<String, Object>> createApplication(
            @Valid @RequestBody LoanApplicationRequest request) {

        Map<String, Object> result =
                loanService.createApplication(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(result);
    }

    // ---------------- ERROR HANDLING ----------------

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidInput(
            IllegalArgumentException exception) {

        Map<String, String> error = new HashMap<>();

        error.put("error", exception.getMessage());

        return ResponseEntity
                .badRequest()
                .body(error);
    }
}
