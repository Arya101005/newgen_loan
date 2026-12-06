
package com.newgen.loan;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanApplicationRequest(

        @NotBlank(message = "Customer name is required")
        @Size(max = 100, message = "Customer name cannot exceed 100 characters")
        String name,

        // Optional for existing customers.
        // LoanService validates DOB when creating a new customer.
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        @NotBlank(message = "Mobile number is required")
        @Pattern(
                regexp = "\\d{10}",
                message = "Mobile number must contain exactly 10 digits"
        )
        String mobile,

        @NotBlank(message = "Loan product is required")
        String product,

        @NotNull(message = "Requested amount is required")
        @DecimalMin(
                value = "0.01",
                message = "Requested amount must be greater than zero"
        )
        BigDecimal requestedAmount,

        @NotNull(message = "Tenure is required")
        @Min(value = 1, message = "Tenure must be at least one month")
        Integer tenureMonths,

        @NotNull(message = "Monthly income is required")
        @DecimalMin(
                value = "0.01",
                message = "Monthly income must be greater than zero"
        )
        BigDecimal monthlyIncome,

        @NotNull(message = "Existing monthly obligations are required")
        @DecimalMin(
                value = "0.00",
                message = "Existing obligations cannot be negative"
        )
        BigDecimal existingMonthlyObligations,

        @NotBlank(message = "Application action is required")
        String action

) {
}
