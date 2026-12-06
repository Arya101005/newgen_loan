# Test Report

Executed on 06 December 2026. Every result below was produced by an actual run;
nothing is projected or assumed.

---

## 1. Build and environment

| Item | Result |
|---|---|
| Java | 17.0.12 LTS |
| Maven Wrapper | 3.3.4 → Maven 3.10.2 |
| Spring Boot | 4.2.0 |
| MySQL | 8.0.43 |
| Build | **BUILD SUCCESS** |
| Application start | **Started LoanSystemApplication**, Tomcat on 8080 |

Verification ran in an isolated copy under `target/verify` against a separate database
`newgen_loan_test`, so the development database and the running instance were never involved.

---

## 2. Unit and validation tests (`./mvnw test`)

```
Tests run: 42, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Class | Tests | Result |
|---|---|---|
| `LoanServiceTest` | 22 | all passed |
| `RequestValidationTest` | 19 | all passed |
| `LoanSystemApplicationTests` | 1 | passed (context loads) |

### LoanServiceTest — business rules

The table lists the scenarios these 22 tests assert; a single test may cover several
related assertions.

| # | Scenario | Expected | Actual |
|---|---|---|---|
| 1 | Valid personal loan | `UNDER_REVIEW`, eligible | passed |
| 2 | EMI, 100 000 @ 12 % for 24 months | 4 707.35 | passed |
| 3 | FOIR for the same loan | 9.415 | passed |
| 4 | Valid education loan | `UNDER_REVIEW` | passed |
| 5 | Education rate applied | 10.000 % | passed |
| 6 | Education EMI, 200 000 @ 10 % for 36 months | 6 453.44 | passed |
| 7 | Education FOIR | 21.511 | passed |
| 8 | Existing obligations included in FOIR | 29.415 | passed |
| 9 | Amount below minimum | `REJECTED`, reason recorded | passed |
| 10 | Amount above maximum | `REJECTED` | passed |
| 11 | Exact minimum amount and tenure | eligible | passed |
| 12 | Exact maximum amount and tenure | eligible | passed |
| 13 | Tenure below minimum | `REJECTED` | passed |
| 14 | Tenure above maximum | `REJECTED` | passed |
| 15 | Income below minimum | `REJECTED` | passed |
| 16 | FOIR above limit | `REJECTED` | passed |
| 17 | FOIR exactly at limit | accepted | passed |
| 18 | FOIR one step below limit | rejected | passed |
| 19 | `DRAFT` action | status `DRAFT`, one history row | passed |
| 20 | `SUBMIT` action | `CREATE` + `SUBMIT` history rows | passed |
| 21 | Invalid product / invalid action | `IllegalArgumentException`, no write | passed |
| 22 | Existing mobile reused | no `insertCustomer` call | passed |
| 23 | New mobile creates customer | `insertCustomer` called | passed |
| 24 | Under-age new customer | rejected | passed |
| 25 | Future date of birth | rejected | passed |
| 26 | Existing customer without DOB | accepted | passed |
| 27 | Duplicate mobile created by a parallel request | customer reused, no 500 | passed |

### RequestValidationTest — input validation

Valid customer and application pass. Rejected as expected: 9-digit mobile, 11-digit mobile,
alphabetic mobile, whitespace-only name, missing DOB, zero amount, negative amount, zero
tenure, negative obligations, missing income, future DOB, blank product, decision `MAYBE`,
blank reviewer, 501-character decision reason, 101-character customer name. A 100-character
name is accepted.

---

## 3. End-to-end lifecycle (executed against `newgen_loan_test`)

Application created through the REST API, then approved, disbursed and pushed.

| Step | Observed |
|---|---|
| Create (250 000, 36 months, income 60 000) | `UNDER_REVIEW`, eligible, EMI 8 303.58, FOIR 22.173 |
| Approve | `UNDER_REVIEW → APPROVED`, reviewer `OFFICER001` |
| Disburse | reference `NG-DISB-…`, response status `CORE_BANKING_PUSH`, event `PENDING` |
| **Immediately after disbursement** | DB status `CORE_BANKING_PUSH`, event `PENDING` — the resting state is real |
| After scheduler (≤ 13 s) | status `EXIT`, event `SUCCESS`, retry 0, one `ng_core_banking` row |
| History API | 6 entries: `CREATE → SUBMIT → APPROVE → DISBURSE → CORE_BANKING_PUSH → EXIT` |

Rejection flow: `UNDER_REVIEW → REJECTED`, 3 history entries, disbursement returns 400,
**0** outbox events created.

---

## 4. Regression suite (`docs/regression-suite.sh`)

```
RESULT: 44 passed, 0 failed
```

| Group | Checks |
|---|---|
| A. Report endpoints | all 10 return 200 |
| B. CSV export | 200, `text/csv` |
| C. PDF export | valid `%PDF-` for 3 report types, unknown key → 400 |
| D. Rejection flow | rejected, disbursement blocked, no outbox event, history recorded |
| E. Duplicate disbursement | first succeeds, second 400, exactly one disbursement row |
| F. Overdue threshold | 1-day and 2-day old reviews untouched, 3-day flagged, `REVIEW_OVERDUE` alert, second run creates 0 |
| G. Utility visibility | runs listed, limit clamping honoured |
| H. History and lookups | history 200/404, details by number, customer by mobile and 404 |
| I. Dashboard | totals match direct SQL counts |
| J. Core Banking completion | reaches `EXIT`, one core row, event `SUCCESS`, final history `EXIT` |

---

## 5. Live-system comparison

Baseline captured before any change and re-checked afterwards.

| Table | Baseline | After |
|---|---|---|
| customer | 5 | 5 |
| loan_application | 5 | 5 |
| application_history | 16 | 16 |
| disbursement | 2 | 2 |
| ng_core_banking | 2 | 2 |
| outbox_event | 2 | 2 |
| system_alerts | 0 | 0 |
| utility_run | 4 | 4 |

No development record was created, modified or deleted. The live app on 8080 was re-verified
after the dependency change and serves the new endpoints (history 200, utility runs 200, PDF 200).

The pre-change database and source are backed up under `target/backup/`.

---

## 6. Not executed — stated so it is not mistaken for a pass

| Area | Status |
|---|---|
| True concurrency (two simultaneous approvals/disbursements) | Not stress-tested. Guards exist (`FOR UPDATE`, status preconditions, unique keys) but were not raced in a load test. |
| Outbox failure injection and 3-retry exhaustion | Not executed. The retry query and failure update were inspected and the retry is known to stop at `retry_count = 3`. |
| Restart during Core Banking processing | Not executed. Expected behaviour: application stays `CORE_BANKING_PUSH`, event stays `PENDING`, next tick continues. |
| Large report pagination (hundreds of rows) | Not executed. PDF tables repeat headers and paginate, but only small datasets were rendered. |
| Browser screenshots | **Not captured.** The capture failed because the Freebuff window was minimised, so the tab was never drawn. UI states were verified through the accessibility tree instead (history modal rendering all six entries, utility run table, PDF buttons enabling). |
| Automated JUnit integration tests | Not added. Integration evidence is the executable shell regression suite above plus the manual E2E run. |
