package com.newgen.loan;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Exercises the loan business rules without touching a database.
class LoanServiceTest {

    private static final LocalDate ADULT_DOB = LocalDate.now().minusYears(30);

    private LoanRepository repository;
    private LoanService service;

    @BeforeEach
    void setUp() {
        repository = mock(LoanRepository.class);
        service = new LoanService(repository);

        when(repository.getProductRules("PERSONAL")).thenReturn(rules(
                "50000", "500000", 12, 60, "20000", "12.000", "50.00"));

        when(repository.getProductRules("EDUCATION")).thenReturn(rules(
                "100000", "1000000", 12, 84, "15000", "10.000", "50.00"));

        // Default: an existing customer is found by mobile number.
        when(repository.findCustomerIdByMobile(anyString())).thenReturn(7L);

        when(repository.insertCustomer(anyString(), any(), anyString()))
                .thenReturn(9L);

        when(repository.insertLoanApplication(
                anyString(), anyLong(), anyString(), any(), anyInt(), any(),
                any(), any(), any(), any(), anyBoolean(), anyString(),
                anyString())).thenReturn(100L);
    }

    // ---------------- Happy paths ----------------

    @Test
    @DisplayName("Valid personal loan is eligible and computes EMI and FOIR")
    void personalLoanIsEligible() {

        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("UNDER_REVIEW");
        assertThat(result.get("eligible")).isEqualTo(true);

        assertThat((BigDecimal) result.get("emi"))
                .isEqualByComparingTo("4707.35");

        assertThat((BigDecimal) result.get("foir"))
                .isEqualByComparingTo("9.415");

        assertThat((BigDecimal) result.get("interestRate"))
                .isEqualByComparingTo("12.000");
    }

    @Test
    @DisplayName("Valid education loan uses the 10% product rate")
    void educationLoanUsesProductRate() {

        Map<String, Object> result = service.createApplication(request(
                "EDUCATION", "200000", 36, "30000", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("UNDER_REVIEW");

        assertThat((BigDecimal) result.get("interestRate"))
                .isEqualByComparingTo("10.000");

        assertThat((BigDecimal) result.get("emi"))
                .isEqualByComparingTo("6453.44");

        assertThat((BigDecimal) result.get("foir"))
                .isEqualByComparingTo("21.511");
    }

    @Test
    @DisplayName("Existing monthly obligations raise FOIR")
    void existingObligationsAreIncludedInFoir() {

        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "10000", "SUBMIT"));

        // (10000 + 4707.35) / 50000 * 100 = 29.4147 -> 29.415
        assertThat((BigDecimal) result.get("foir"))
                .isEqualByComparingTo("29.415");
    }

    // ---------------- Product boundary rules ----------------

    @Test
    @DisplayName("Amount below the product minimum is rejected")
    void amountBelowMinimumIsRejected() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "49999", 24, "50000", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("REJECTED");
        assertThat(result.get("eligible")).isEqualTo(false);
        assertThat(result.get("eligibilityReasons").toString())
                .contains("below product minimum");
    }

    @Test
    @DisplayName("Amount above the product maximum is rejected")
    void amountAboveMaximumIsRejected() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "500001", 24, "50000", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("REJECTED");
        assertThat(result.get("eligibilityReasons").toString())
                .contains("exceeds product maximum");
    }

    @Test
    @DisplayName("Exact minimum amount and tenure are eligible")
    void exactMinimumBoundariesAreEligible() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "50000", 12, "20000", "0", "SUBMIT"));

        assertThat(result.get("eligible")).isEqualTo(true);
    }

    @Test
    @DisplayName("Exact maximum amount and tenure are eligible")
    void exactMaximumBoundariesAreEligible() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "500000", 60, "50000", "0", "SUBMIT"));

        assertThat(result.get("eligible")).isEqualTo(true);
    }

    @Test
    @DisplayName("Tenure below the product minimum is rejected")
    void tenureBelowMinimumIsRejected() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 11, "50000", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("REJECTED");
        assertThat(result.get("eligibilityReasons").toString())
                .contains("tenure is outside");
    }

    @Test
    @DisplayName("Tenure above the product maximum is rejected")
    void tenureAboveMaximumIsRejected() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 61, "50000", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("REJECTED");
        assertThat(result.get("eligibilityReasons").toString())
                .contains("tenure is outside");
    }

    @Test
    @DisplayName("Income below the product minimum is rejected")
    void incomeBelowMinimumIsRejected() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 24, "19999", "0", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("REJECTED");
        assertThat(result.get("eligibilityReasons").toString())
                .contains("income is below");
    }

    @Test
    @DisplayName("FOIR above the permitted limit is rejected")
    void foirAboveLimitIsRejected() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "400000", 24, "20000", "15000", "SUBMIT"));

        assertThat(result.get("status")).isEqualTo("REJECTED");
        assertThat(result.get("eligibilityReasons").toString())
                .contains("FOIR exceeds");
    }

    @Test
    @DisplayName("FOIR exactly on the limit is accepted, one step below is not")
    void foirBoundaryIsExclusive() {

        // The first call computes FOIR = 9.415 for this request.
        when(repository.getProductRules("PERSONAL")).thenReturn(rules(
                "50000", "500000", 12, 60, "20000", "12.000", "9.415"));

        assertThat(service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"))
                .get("eligible")).isEqualTo(true);

        when(repository.getProductRules("PERSONAL")).thenReturn(rules(
                "50000", "500000", 12, 60, "20000", "12.000", "9.414"));

        assertThat(service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"))
                .get("eligible")).isEqualTo(false);
    }

    // ---------------- Lifecycle rules ----------------

    @Test
    @DisplayName("DRAFT action saves the application without an eligibility decision")
    void draftActionStaysDraft() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "10000", 24, "50000", "0", "DRAFT"));

        assertThat(result.get("status")).isEqualTo("DRAFT");

        // Only the CREATE entry is written for a draft.
        verify(repository, times(1)).insertApplicationHistory(
                anyLong(), anyString(), any(), anyString(), anyString(),
                anyString());
    }

    @Test
    @DisplayName("SUBMIT action writes both CREATE and SUBMIT history entries")
    void submitActionWritesBothHistoryEntries() {
        service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"));

        verify(repository).insertApplicationHistory(
                100L, "CREATE", null, "DRAFT", "CUSTOMER",
                "Loan application created");

        verify(repository).insertApplicationHistory(
                100L, "SUBMIT", "DRAFT", "UNDER_REVIEW", "SYSTEM",
                "All eligibility rules passed");
    }

    @Test
    @DisplayName("Unknown product is rejected before any database write")
    void invalidProductIsRejected() {
        assertThatThrownBy(() -> service.createApplication(request(
                "GOLD", "100000", 24, "50000", "0", "SUBMIT")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid loan product");

        verify(repository, never()).insertLoanApplication(
                anyString(), anyLong(), anyString(), any(), anyInt(), any(),
                any(), any(), any(), any(), anyBoolean(), anyString(),
                anyString());
    }

    @Test
    @DisplayName("Unknown action is rejected")
    void invalidActionIsRejected() {
        assertThatThrownBy(() -> service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "CANCEL")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Action must be DRAFT or SUBMIT");
    }

    // ---------------- Customer handling ----------------

    @Test
    @DisplayName("Existing mobile number reuses the customer record")
    void existingCustomerIsReused() {
        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"));

        assertThat(result.get("customerReused")).isEqualTo(true);
        assertThat(result.get("customerId")).isEqualTo(7L);

        verify(repository, never()).insertCustomer(
                anyString(), any(), anyString());
    }

    @Test
    @DisplayName("New mobile number creates a customer record")
    void newCustomerIsCreated() {
        when(repository.findCustomerIdByMobile(anyString())).thenReturn(null);

        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"));

        assertThat(result.get("customerReused")).isEqualTo(false);
        assertThat(result.get("customerId")).isEqualTo(9L);

        verify(repository).insertCustomer(anyString(), any(), anyString());
    }

    @Test
    @DisplayName("Duplicate mobile created by a parallel request is reused")
    void duplicateKeyRaceReusesExistingCustomer() {

        // The first lookup misses, the insert collides with a parallel
        // request, and the re-lookup finds the row that won the race.
        when(repository.findCustomerIdByMobile(anyString()))
                .thenReturn(null, 42L);

        when(repository.insertCustomer(anyString(), any(), anyString()))
                .thenThrow(new DuplicateKeyException("duplicate mobile"));

        Map<String, Object> result = service.createApplication(request(
                "PERSONAL", "100000", 24, "50000", "0", "SUBMIT"));

        assertThat(result.get("customerReused")).isEqualTo(true);
        assertThat(result.get("customerId")).isEqualTo(42L);
    }

    @Test
    @DisplayName("Under-age new customer is rejected")
    void underAgeCustomerIsRejected() {
        when(repository.findCustomerIdByMobile(anyString())).thenReturn(null);
        when(repository.getProductRules("PERSONAL")).thenReturn(rules(
                "50000", "500000", 12, 60, "20000", "12.000", "50.00"));

        LoanApplicationRequest request = new LoanApplicationRequest(
                "Too Young",
                LocalDate.now().minusYears(20),
                "9000000001",
                "PERSONAL",
                new BigDecimal("100000"),
                24,
                new BigDecimal("50000"),
                BigDecimal.ZERO,
                "SUBMIT"
        );

        assertThatThrownBy(() -> service.createApplication(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 21 and 60");
    }

    @Test
    @DisplayName("Future date of birth is rejected for a new customer")
    void futureDateOfBirthIsRejected() {
        when(repository.findCustomerIdByMobile(anyString())).thenReturn(null);

        LoanApplicationRequest request = new LoanApplicationRequest(
                "Future Person",
                LocalDate.now().plusDays(1),
                "9000000002",
                "PERSONAL",
                new BigDecimal("100000"),
                24,
                new BigDecimal("50000"),
                BigDecimal.ZERO,
                "SUBMIT"
        );

        assertThatThrownBy(() -> service.createApplication(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid date of birth");
    }

    @Test
    @DisplayName("Existing customer does not require a date of birth")
    void existingCustomerNeedsNoDateOfBirth() {
        LoanApplicationRequest request = new LoanApplicationRequest(
                "Existing Person",
                null,
                "9000000003",
                "PERSONAL",
                new BigDecimal("100000"),
                24,
                new BigDecimal("50000"),
                BigDecimal.ZERO,
                "SUBMIT"
        );

        assertThat(service.createApplication(request).get("customerReused"))
                .isEqualTo(true);
    }

    // ---------------- Helpers ----------------

    private LoanApplicationRequest request(
            String product,
            String amount,
            int tenure,
            String income,
            String obligations,
            String action
    ) {
        return new LoanApplicationRequest(
                "Test Customer",
                ADULT_DOB,
                "9000000000",
                product,
                new BigDecimal(amount),
                tenure,
                new BigDecimal(income),
                new BigDecimal(obligations),
                action
        );
    }

    private Map<String, Object> rules(
            String minAmount,
            String maxAmount,
            int minTenure,
            int maxTenure,
            String minIncome,
            String rate,
            String maxFoir
    ) {
        Map<String, Object> rules = new LinkedHashMap<>();

        rules.put("min_amount", new BigDecimal(minAmount));
        rules.put("max_amount", new BigDecimal(maxAmount));
        rules.put("min_tenure", minTenure);
        rules.put("max_tenure", maxTenure);
        rules.put("min_income", new BigDecimal(minIncome));
        rules.put("annual_interest_rate", new BigDecimal(rate));
        rules.put("max_foir", new BigDecimal(maxFoir));

        return rules;
    }
}
