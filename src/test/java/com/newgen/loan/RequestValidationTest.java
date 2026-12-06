package com.newgen.loan;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

// Validates the request records exactly as the controllers receive them.
class RequestValidationTest {

    private final Validator validator =
            Validation.buildDefaultValidatorFactory().getValidator();

    // ---------------- CustomerRequest ----------------

    @Test
    @DisplayName("A valid customer request has no violations")
    void validCustomerPasses() {
        assertThat(validate(new CustomerRequest(
                "Valid Customer",
                LocalDate.now().minusYears(30),
                "9876543210"
        ))).isEmpty();
    }

    @Test
    @DisplayName("Mobile number with 9 digits is rejected")
    void shortMobileIsRejected() {
        assertThat(messages(new CustomerRequest(
                "Valid Customer",
                LocalDate.now().minusYears(30),
                "987654321"
        ))).contains("Mobile number must contain exactly 10 digits");
    }

    @Test
    @DisplayName("Mobile number with 11 digits is rejected")
    void longMobileIsRejected() {
        assertThat(messages(new CustomerRequest(
                "Valid Customer",
                LocalDate.now().minusYears(30),
                "98765432101"
        ))).contains("Mobile number must contain exactly 10 digits");
    }

    @Test
    @DisplayName("Non-numeric mobile number is rejected")
    void alphabeticMobileIsRejected() {
        assertThat(messages(new CustomerRequest(
                "Valid Customer",
                LocalDate.now().minusYears(30),
                "98765abcde"
        ))).contains("Mobile number must contain exactly 10 digits");
    }

    @Test
    @DisplayName("Whitespace-only name is rejected")
    void blankNameIsRejected() {
        assertThat(messages(new CustomerRequest(
                "   ",
                LocalDate.now().minusYears(30),
                "9876543210"
        ))).contains("Customer name is required");
    }

    @Test
    @DisplayName("Name of exactly 100 characters is accepted")
    void nameAtMaximumLengthIsAccepted() {
        assertThat(validate(new CustomerRequest(
                "N".repeat(100),
                LocalDate.now().minusYears(30),
                "9876543210"
        ))).isEmpty();
    }

    @Test
    @DisplayName("Name longer than 100 characters is rejected")
    void longNameIsRejected() {
        assertThat(messages(new CustomerRequest(
                "N".repeat(101),
                LocalDate.now().minusYears(30),
                "9876543210"
        ))).contains("Customer name cannot exceed 100 characters");
    }

    @Test
    @DisplayName("Missing date of birth is rejected")
    void missingDateOfBirthIsRejected() {
        assertThat(messages(new CustomerRequest(
                "Valid Customer",
                null,
                "9876543210"
        ))).contains("Date of birth is required");
    }

    // ---------------- LoanApplicationRequest ----------------

    @Test
    @DisplayName("A valid loan application has no violations")
    void validApplicationPasses() {
        assertThat(validate(application(
                new BigDecimal("100000"), 24,
                new BigDecimal("50000"), BigDecimal.ZERO,
                LocalDate.now().minusYears(30), "9000000000"
        ))).isEmpty();
    }

    @Test
    @DisplayName("Zero requested amount is rejected")
    void zeroAmountIsRejected() {
        assertThat(messages(application(
                BigDecimal.ZERO, 24,
                new BigDecimal("50000"), BigDecimal.ZERO,
                LocalDate.now().minusYears(30), "9000000000"
        ))).contains("Requested amount must be greater than zero");
    }

    @Test
    @DisplayName("Negative requested amount is rejected")
    void negativeAmountIsRejected() {
        assertThat(messages(application(
                new BigDecimal("-100"), 24,
                new BigDecimal("50000"), BigDecimal.ZERO,
                LocalDate.now().minusYears(30), "9000000000"
        ))).contains("Requested amount must be greater than zero");
    }

    @Test
    @DisplayName("Zero tenure is rejected")
    void zeroTenureIsRejected() {
        assertThat(messages(application(
                new BigDecimal("100000"), 0,
                new BigDecimal("50000"), BigDecimal.ZERO,
                LocalDate.now().minusYears(30), "9000000000"
        ))).contains("Tenure must be at least one month");
    }

    @Test
    @DisplayName("Negative existing obligations are rejected")
    void negativeObligationsAreRejected() {
        assertThat(messages(application(
                new BigDecimal("100000"), 24,
                new BigDecimal("50000"), new BigDecimal("-1"),
                LocalDate.now().minusYears(30), "9000000000"
        ))).contains("Existing obligations cannot be negative");
    }

    @Test
    @DisplayName("Missing monthly income is rejected")
    void missingIncomeIsRejected() {
        assertThat(messages(application(
                new BigDecimal("100000"), 24,
                null, BigDecimal.ZERO,
                LocalDate.now().minusYears(30), "9000000000"
        ))).contains("Monthly income is required");
    }

    @Test
    @DisplayName("Future date of birth is rejected")
    void futureDateOfBirthIsRejected() {
        assertThat(messages(application(
                new BigDecimal("100000"), 24,
                new BigDecimal("50000"), BigDecimal.ZERO,
                LocalDate.now().plusDays(1), "9000000000"
        ))).contains("Date of birth must be in the past");
    }

    @Test
    @DisplayName("Blank product is rejected")
    void blankProductIsRejected() {
        LoanApplicationRequest request = new LoanApplicationRequest(
                "Test Customer",
                LocalDate.now().minusYears(30),
                "9000000000",
                " ",
                new BigDecimal("100000"),
                24,
                new BigDecimal("50000"),
                BigDecimal.ZERO,
                "SUBMIT"
        );

        assertThat(messages(request)).contains("Loan product is required");
    }

    // ---------------- CreditReviewRequest ----------------

    @Test
    @DisplayName("APPROVE and REJECT are the only accepted decisions")
    void decisionPatternIsEnforced() {
        assertThat(validate(new CreditReviewRequest(
                "OFFICER001", "APPROVE", "Looks good"))).isEmpty();

        assertThat(validate(new CreditReviewRequest(
                "OFFICER001", "REJECT", "Not eligible"))).isEmpty();

        assertThat(messages(new CreditReviewRequest(
                "OFFICER001", "MAYBE", "Unsure")))
                .isNotEmpty();
    }

    @Test
    @DisplayName("Blank reviewer code is rejected")
    void blankReviewerIsRejected() {
        assertThat(validate(new CreditReviewRequest(
                " ", "APPROVE", "Looks good"))).isNotEmpty();
    }

    @Test
    @DisplayName("Decision reason longer than 500 characters is rejected")
    void longDecisionReasonIsRejected() {
        assertThat(validate(new CreditReviewRequest(
                "OFFICER001", "APPROVE", "x".repeat(501)))).isNotEmpty();
    }

    // ---------------- Helpers ----------------

    private <T> Set<ConstraintViolation<T>> validate(T target) {
        return validator.validate(target);
    }

    private <T> Set<String> messages(T target) {
        return validator.validate(target)
                .stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toSet());
    }

    private LoanApplicationRequest application(
            BigDecimal amount,
            int tenure,
            BigDecimal income,
            BigDecimal obligations,
            LocalDate dateOfBirth,
            String mobile
    ) {
        return new LoanApplicationRequest(
                "Test Customer",
                dateOfBirth,
                mobile,
                "PERSONAL",
                amount,
                tenure,
                income,
                obligations,
                "SUBMIT"
        );
    }
}
