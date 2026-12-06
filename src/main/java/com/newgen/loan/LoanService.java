
package com.newgen.loan;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LoanService {

    private final LoanRepository loanRepository;

    private static final MathContext MATH_CONTEXT =
            MathContext.DECIMAL128;

    public LoanService(LoanRepository loanRepository) {
        this.loanRepository = loanRepository;
    }

    // Create and save a loan application.
    // An existing customer can have multiple loan applications.
    @Transactional
    public Map<String, Object> createApplication(
            LoanApplicationRequest request) {

        // 1. Validate loan product
        String product = request.product().trim().toUpperCase();

        if (!product.equals("PERSONAL")
                && !product.equals("EDUCATION")) {
            throw new IllegalArgumentException(
                    "Invalid loan product"
            );
        }

        // 2. Validate application action
        String action = request.action().trim().toUpperCase();

        if (!action.equals("DRAFT")
                && !action.equals("SUBMIT")) {
            throw new IllegalArgumentException(
                    "Action must be DRAFT or SUBMIT"
            );
        }

        // 3. Normalize customer details
        String mobile = request.mobile().trim();
        String customerName = request.name().trim();

        // 4. Find an existing customer using the unique mobile number.
        // If found, reuse that customer_id instead of creating a duplicate.
        Long customerId =
                loanRepository.findCustomerIdByMobile(mobile);

        boolean customerReused = customerId != null;

        // 5. Create a customer only if the mobile number is new.
        if (!customerReused) {

            LocalDate dob = request.dateOfBirth();

            if (dob == null || dob.isAfter(LocalDate.now())) {
                throw new IllegalArgumentException(
                        "Please provide a valid date of birth"
                );
            }

            int age = Period.between(
                    dob,
                    LocalDate.now()
            ).getYears();

            if (age < 21 || age > 60) {
                throw new IllegalArgumentException(
                        "Customer age must be between 21 and 60 years"
                );
            }

            try {
                customerId = loanRepository.insertCustomer(
                        customerName,
                        dob,
                        mobile
                );
            } catch (DuplicateKeyException duplicate) {

                // A parallel request created the same mobile number between
                // the lookup above and this insert. Reuse that customer
                // instead of failing the request with a server error.
                Long existingCustomerId =
                        loanRepository.findCustomerIdByMobile(mobile);

                if (existingCustomerId == null) {
                    throw duplicate;
                }

                customerId = existingCustomerId;
                customerReused = true;
            }
        }

        // 6. Get loan product rules from the database.
        // Eligibility is calculated separately for every application.
        Map<String, Object> rules =
                loanRepository.getProductRules(product);

        BigDecimal minAmount =
                (BigDecimal) rules.get("min_amount");

        BigDecimal maxAmount =
                (BigDecimal) rules.get("max_amount");

        int minTenure =
                ((Number) rules.get("min_tenure")).intValue();

        int maxTenure =
                ((Number) rules.get("max_tenure")).intValue();

        BigDecimal minIncome =
                (BigDecimal) rules.get("min_income");

        BigDecimal interestRate =
                (BigDecimal) rules.get("annual_interest_rate");

        BigDecimal maxFoir =
                (BigDecimal) rules.get("max_foir");

        // 7. Calculate EMI using the reducing balance method.
        BigDecimal monthlyRate = interestRate.divide(
                new BigDecimal("1200"),
                MATH_CONTEXT
        );

        BigDecimal factor = BigDecimal.ONE
                .add(monthlyRate)
                .pow(request.tenureMonths(), MATH_CONTEXT);

        BigDecimal emi = request.requestedAmount()
                .multiply(monthlyRate, MATH_CONTEXT)
                .multiply(factor, MATH_CONTEXT)
                .divide(
                        factor.subtract(BigDecimal.ONE),
                        MATH_CONTEXT
                )
                .setScale(2, RoundingMode.HALF_UP);

        // 8. Calculate FOIR.
        BigDecimal totalObligations =
                request.existingMonthlyObligations().add(emi);

        BigDecimal foir = totalObligations
                .multiply(new BigDecimal("100"))
                .divide(
                        request.monthlyIncome(),
                        3,
                        RoundingMode.HALF_UP
                );

        // 9. Check eligibility for this loan application.
        List<String> reasons = new ArrayList<>();

        if (request.requestedAmount().compareTo(minAmount) < 0) {
            reasons.add(
                    "Loan amount is below product minimum"
            );
        }

        if (request.requestedAmount().compareTo(maxAmount) > 0) {
            reasons.add(
                    "Loan amount exceeds product maximum"
            );
        }

        if (request.tenureMonths() < minTenure
                || request.tenureMonths() > maxTenure) {
            reasons.add(
                    "Loan tenure is outside the allowed range"
            );
        }

        if (request.monthlyIncome().compareTo(minIncome) < 0) {
            reasons.add(
                    "Monthly income is below product minimum"
            );
        }

        if (foir.compareTo(maxFoir) > 0) {
            reasons.add(
                    "FOIR exceeds the permitted limit"
            );
        }

        boolean eligible = reasons.isEmpty();

        String eligibilityReasons = eligible
                ? "All eligibility rules passed"
                : String.join("; ", reasons);

        // 10. Determine application status.
        String status;

        if (action.equals("DRAFT")) {
            status = "DRAFT";
        } else {
            status = eligible
                    ? "UNDER_REVIEW"
                    : "REJECTED";
        }

        // 11. Generate a unique application number.
        String applicationNumber =
                "NG" + UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 16)
                        .toUpperCase();

        // 12. Save the new loan application against the customer.
        // Multiple applications can reference the same customer_id.
        Long applicationId =
                loanRepository.insertLoanApplication(
                        applicationNumber,
                        customerId,
                        product,
                        request.requestedAmount(),
                        request.tenureMonths(),
                        request.monthlyIncome(),
                        request.existingMonthlyObligations(),
                        interestRate,
                        emi,
                        foir,
                        eligible,
                        eligibilityReasons,
                        status
                );

        // 13. Record application creation in application history.
        loanRepository.insertApplicationHistory(
                applicationId,
                "CREATE",
                null,
                "DRAFT",
                "CUSTOMER",
                "Loan application created"
        );

        // 14. Record submission if the customer submitted the application.
        if (action.equals("SUBMIT")) {
            loanRepository.insertApplicationHistory(
                    applicationId,
                    "SUBMIT",
                    "DRAFT",
                    status,
                    "SYSTEM",
                    eligibilityReasons
            );
        }

        // 15. Return the application result.
        Map<String, Object> result = new LinkedHashMap<>();

        result.put("applicationId", applicationId);
        result.put("applicationNumber", applicationNumber);
        result.put("customerId", customerId);
        result.put("customerReused", customerReused);
        result.put("product", product);
        result.put("status", status);
        result.put("eligible", eligible);
        result.put("emi", emi);
        result.put("foir", foir);
        result.put("interestRate", interestRate);
        result.put("eligibilityReasons", eligibilityReasons);

        result.put(
                "message",
                customerReused
                        ? "Loan application created using the existing customer record"
                        : "New customer and loan application created successfully"
        );

        return result;
    }
}
