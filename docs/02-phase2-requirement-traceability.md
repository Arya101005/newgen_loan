# Phase 2 — Requirement Traceability Matrix

**Project:** NewGen Mini Loan Origination System
**Date:** 06 December 2026
**Code changes made:** **None.**

---

## 0. Important note on requirement source

No assignment document exists in the project (`find` over the workspace returned only `HELP.md` and this `docs/` folder), and none was attached to the Phase 2 request.

The matrix below is therefore traced against **the only requirement text actually supplied** — the project brief, section 4 ("PROJECT FUNCTIONAL REQUIREMENTS", items 1–16 and the lifecycle line) plus the verification emphasis list in section 6. Each requirement's wording is quoted from that brief.

Every row whose verdict would change with the official assignment wording is marked **⚑** and collected in section 4. Those are interpretation questions, not defects.

**Result vocabulary**

- **PASS** — implemented and observed working with evidence.
- **PARTIAL (untested)** — implemented and inspected; the specific behaviour has not been executed, so it is neither passed nor failed.
- **PARTIAL (gap)** — implemented incompletely relative to the brief.
- **FAIL** — proven not to meet the requirement.
- **NOT VERIFIED** — cannot be judged without the official wording or without a write-enabled test.

---

## 1. Lifecycle

Brief: `DRAFT → UNDER_REVIEW → APPROVED / REJECTED → DISBURSEMENT → CORE_BANKING_PUSH → EXIT`

| State | Column value | Entered by | Evidence of use |
|---|---|---|---|
| DRAFT | `DRAFT` | `LoanService.createApplication` when `action=DRAFT` | enum present; no current row |
| UNDER_REVIEW | `UNDER_REVIEW` | `LoanService`, `SUBMIT` + eligible | 0 rows now (all reviewed) |
| APPROVED | `APPROVED` | `CreditReviewService` decision `APPROVE` | 0 rows now (all progressed) |
| REJECTED | `REJECTED` | `LoanService` (ineligible) or review `REJECT` | 3 rows |
| DISBURSEMENT | `DISBURSED` | `DisbursementService` | 0 rows now (all progressed) |
| CORE_BANKING_PUSH | `CORE_BANKING_PUSH` | **never assigned by any code path** | **0 rows** |
| EXIT | `EXIT` | `CoreBankingService` after successful push | 2 rows |

`DISBURSED → EXIT` happens directly; the intermediate state is only recorded as the *history action* `CORE_BANKING_PUSH`.

---

## 2. Traceability matrix

| ID | Requirement (source text) | Implementation | Tables | Endpoint / trigger | Verification method | Result | Evidence | Missing work |
|---|---|---|---|---|---|---|---|---|
| **REQ-01** ⚑ | "Customer management." | `LoanController` (create/list/get/search/by-mobile), `LoanRepository`, `CustomerRequest` | `customer` | `GET/POST /api/customers`, `GET /api/customers/{id}`, `GET /api/customers/by-mobile/{mobile}` | Live GET + 4 negative POSTs (executed); inspection | **PASS** | 200 with 5 customers; duplicate mobile → 400; age 20 → 400; future DOB → 400; bad mobile → 400; unknown id → 404 | Confirm whether *update/delete* is in scope. Customer-create success path not executed (would write) |
| **REQ-02** ⚑ | "Loan application creation." | `LoanService.createApplication` (`@Transactional`), `LoanApplicationRequest` | `loan_application`, `customer`, `application_history`, `product_rules` | `POST /api/applications` | 6 negative POSTs executed; success path **not** executed | **PARTIAL (untested)** | Negative/zero amount, bad product, bad action, bad mobile, blank name → 400, 0 rows created. Code writes application + `CREATE` (+ `SUBMIT`) history atomically | Execute success path in an isolated DB (`DRAFT` and `SUBMIT` variants) |
| **REQ-03** | "Personal and education loan products." | `product` ENUM column; `LoanService` whitelist; `LoanRepository.getProductRules` | `product_rules`, `loan_application.product` | `POST /api/applications` | DB read + negative probe | **PASS** | Both rows seeded `active=1`; product `GOLD` → 400 | None |
| **REQ-04** ⚑ | "Product eligibility validation." | `LoanService` steps 6–9; persists `eligible` + `eligibility_reasons` | `product_rules`, `loan_application` | `POST /api/applications` | Inspection; boundaries **not** executed | **PARTIAL (untested)** | Checks amount min/max, tenure min/max, min income, FOIR vs `max_foir`; reasons accumulated | Boundary execution (exactly min/max, exact FOIR limit) |
| **REQ-05** | "EMI calculation." | `LoanService` step 7 — reducing balance, `DECIMAL128`, scale 2 | `loan_application.proposed_emi` | `POST /api/applications`; displayed in review UI | Inspection only | **PARTIAL (untested)** | Formula present and mathematically standard; no executed numeric assertion | Unit test with independently computed expected EMI |
| **REQ-06** ⚑ | "FOIR calculation." | `LoanService` step 8 — `(obligations + EMI)×100/income`, scale 3 | `loan_application.foir_percentage` | `POST /api/applications` | Inspection only | **PARTIAL (untested)** | Compared with `max_foir` using `>` (exactly 50.000 passes) | Boundary test; confirm `>` vs `>=` |
| **REQ-07** ⚑ | "Credit review and decision." | `CreditReviewController`, `CreditReviewService` (`FOR UPDATE`, status guard), `CreditReviewDetailsController`; review page in `index.html`/`script.js` | `loan_application` (`status`, `reviewer_code`, `decided_at`, `decision_reason`), `application_history` | `POST /api/credit-review/{id}`, `GET …/details`, `GET …/by-number/{n}/details` | 3 negative POSTs executed; approve/reject **not** executed | **PARTIAL (untested)** | Non-`UNDER_REVIEW` → 400; missing app → 400; decision `MAYBE` → 400; details by id/number 200/404. Repeated review blocked by status guard | Execute approve + reject; verify remarks/`decided_at` persistence |
| **REQ-08** ⚑ | "Loan disbursement." | `DisbursementService` (`@Transactional`, `FOR UPDATE`), `disbursements.html` | `disbursement`, `loan_application`, `application_history`, `outbox_event` | `POST /api/disbursements/{id}` | 2 negative POSTs executed; success **not** executed | **PARTIAL (untested)** | Non-`APPROVED` → 400; missing app → 400; no `APPROVED` application currently exists to test the success path | Execute success path; verify amount = requested, reference unique, outbox row created |
| **REQ-09** ⚑ | "Core Banking integration." | `CoreBankingService`, `CoreBankingController`, `core-banking.html` | `ng_core_banking`, `outbox_event`, `loan_application`, `disbursement` | Scheduled push; `GET /api/core-banking/events` | Runtime data + API | **PASS** | 2 core-banking rows, both events `SUCCESS`, no duplicates. Failure/retry paths untested | Failure injection (Phase 6) |
| **REQ-10** | "Outbox-based processing." | `DisbursementService` inserts event; `CoreBankingService` consumes; `SKIP LOCKED`; UNIQUE `(application_id, event_type)` | `outbox_event` | Scheduled (10 s `fixedDelay`) | DB constraints + runtime data | **PASS** | 2 events; UNIQUE + CHECK constraints present; both processed | None |
| **REQ-11** ⚑ | "Overdue application review." | `OverdueReviewService.runOverdueReview`, `OverdueReviewController`, `OverdueReportController` | `utility_run`, `system_alerts`, `loan_application` | `POST /api/utilities/overdue-review/run`; `GET /api/reports/overdue-reviews`; `GET /api/reports/overdue-applications/export` | DB history + live GET | **PASS** | `utility_run` 4 runs: run 3 processed 1 → 1 alert; run 4 processed 1 → 0 alerts (idempotent). Report + CSV return 200 | Execute threshold boundary (0/2/3 days); confirm the "2 days" figure |
| **REQ-12** | "Automated overdue alerts." | `system_alerts` insert with `NOT EXISTS` + UNIQUE `(application_id, alert_type)`; cron `0 0 8 * * *` | `system_alerts` | Cron 08:00 daily | DB evidence | **PASS** | Duplicate prevention proven by run 3 vs run 4. `system_alerts` currently 0 rows — the single alert created in run 3 was removed outside the app at some point (data observation, not a code defect) | Confirm required schedule/timezone |
| **REQ-13** ⚑ | "Dashboard metrics." | `LoanController` + `LoanRepository` aggregates; cards in `index.html`, `loadDashboard` in `script.js` | `loan_application`, `disbursement` | `GET /api/dashboard/summary`, `GET /api/dashboard/applications` | Live GET; arithmetic cross-check vs DB | **PASS** | 200; `approved=2` = 2 `EXIT` rows; `disbursed=2` = 2 disbursement rows; `underReview=0`; `totalApplications=5`; recent 5 by `created_at` | Confirm definitions: `approved` is cumulative (incl. EXIT); `disbursed` counts transactions, not applications |
| **REQ-14** ⚑ | "Reports and CSV exports." | `ReportController` (10 endpoints), `OverdueReportController` (server CSV), `exportReportCSV` (client CSV) | all 9 tables (reports touch 6) | 10 `GET /api/reports/*` + `/overdue-applications/export` | Live GET of all 10 + CSV | **PASS** | All 10 → 200 with real data; CSV → `text/csv`, `attachment; filename=pending_reviews.csv`, correct 8-column header. SQL mirrors `reports.sql` | Confirm required columns; note the "overdue" export actually contains *all* pending reviews plus an `OverdueFlag` (Yes/No) |
| **REQ-15** ⚑ | "PDF printing/export." | `exportReportPDF` → `window.print()`; print stylesheet in `style.css`; `index.html` print block | — | Browser print dialog | Code inspection | **PARTIAL (gap)** | Produces a browser print/PDF, not a generated PDF file from the server | Confirm print-to-PDF satisfies "PDF export" |
| **REQ-16** | "Application history tracking." | 4 INSERT sites: `LoanRepository`, `CreditReviewService`, `DisbursementService`, `CoreBankingService` | `application_history` | **No read endpoint exists** | DB read + code search | **PARTIAL (gap)** | 16 rows, 0 orphans, every application has `CREATE`. **Zero SELECTs** against the table and no UI shows it — history is write-only | Confirm whether history must be viewable; if so, a read endpoint + panel would be new functionality |
| **REQ-17** ⚑ | Lifecycle "… → CORE_BANKING_PUSH → EXIT" | `LoanRepository` core-push path sets `EXIT` directly | `loan_application.status` | — | DB read | **PARTIAL (gap)** | `CORE_BANKING_PUSH` never assigned (0 rows), though it exists in the enum and as a history action | Confirm whether the intermediate state is mandatory |
| **REQ-18** ⚑ | "The existing implementation reportedly uses Spring scheduled processing. Verify the actual implementation…" | `SchedulingConfig` (`@EnableScheduling`), `CoreBankingService` `@Scheduled(fixedDelay=10000)`, `OverdueReviewService` `@Scheduled(cron="0 0 8 * * *")` | `outbox_event`, `utility_run` | In-process scheduler | Code + live evidence | **PASS** | Confirmed: two Spring `@Scheduled` methods, no OS cron or external scheduler. Both have manual/report visibility | Confirm required cadence; note 10 s polling and 08:00 cron are hard-coded |
| **REQ-19** ⚑ | "Duplicate prevention" (brief §6) | UNIQUE `customer.mobile`, `loan_application.application_number`, `disbursement.application_id`, `disbursement.reference`, `ng_core_banking.application_id`, `outbox_event(app,type)`, `system_alerts(app,type)` + status guards | 6 tables | all write paths | Schema read + integrity probes | **PASS** | All duplicate probes returned 0; disbursement/review guarded by `FOR UPDATE` + status precondition | Confirm concurrency requirement; note customer-create check-then-insert is not atomic (D-06) |
| **REQ-20** | "Outbox retries" (brief §6) | `retry_count < 3`, `next_attempt_at` = +1 minute, `error_message` ≤ 1000 chars | `outbox_event` | Scheduled | Inspection | **PARTIAL (untested)** | Retry query and failure update are correct; the 3-failure terminal state has never been exercised | Failure-injection test; note exhaustion is silent (no alert) |

**Totals: 10 PASS · 10 PARTIAL · 0 FAIL · 0 NOT VERIFIED.**

The ten PARTIAL rows are dominated by *"not executed yet"* (REQ-02, 04, 05, 06, 07, 08, 20) rather than defects; only REQ-15, 16 and 17 are **gaps** in the delivered behaviour.

---

## 3. Coverage cross-check

| Dimension | Count | Notes |
|---|---|---|
| Endpoints in code | 21 | all 21 exercised (GET) or negatively exercised (POST) except 4 success-path POSTs |
| Success-path POSTs never executed | 4 | `POST /api/customers`, `/api/applications`, `/api/credit-review/{id}`, `/api/disbursements/{id}`, plus `/api/utilities/overdue-review/run` (writes) |
| Tables written by code | 8 of 9 | `product_rules` is read-only by design |
| Tables read by code | 7 of 9 | `utility_run` is written and never read back; `application_history` likewise |
| Java classes traced | 19 of 19 | every class maps to at least one requirement |
| Frontend files traced | 5 of 5 | `index.html`, `disbursements.html`, `core-banking.html`, `script.js`, `style.css` |

Two tables (`utility_run`, `application_history`) are **audit-only**: written by the system and never surfaced. `utility_run` is at least visible in the core-banking page join? — no: `CoreBankingController` does not join `utility_run`. It is entirely invisible through the API.

---

## 4. Open interpretation points (⚑) — need the official wording

| # | Question | Why it matters | Current behaviour |
|---|---|---|---|
| Q1 | Is customer **update/delete** required? | REQ-01 verdict | Not implemented |
| Q2 | Are the age bounds **21–60** specified, and is age checked at application or at customer creation? | REQ-01/02 | Both, at creation; re-validated only when creating a new customer |
| Q3 | Is the overdue threshold **> 2 days**? | REQ-11 | `DATEDIFF > 2` (exactly 2 days = not overdue) in all three places |
| Q4 | Must the overdue **alert frequency/time** be specified (e.g. daily 08:00)? | REQ-12/18 | Cron `0 0 8 * * *`, server timezone |
| Q5 | Is **branch** selection required? | REQ-14 | `branch_code`/`branch_name` always default `CHN001` — no code sets them |
| Q6 | Must the lifecycle include the **`CORE_BANKING_PUSH` state**? | REQ-17 | Never assigned |
| Q7 | Must **application history be viewable** in the UI/API? | REQ-16 | Write-only |
| Q8 | Does **print-to-PDF** satisfy "PDF export"? | REQ-15 | `window.print()` |
| Q9 | Are **partial disbursement** or a **payment reference** input required? | REQ-08 | Full approved amount, auto-generated reference |
| Q10 | Are the **dashboard definitions** specified (`approved`, `disbursed`)? | REQ-13 | `approved` = cumulative incl. EXIT; `disbursed` = disbursement rows |
| Q11 | Is the **exact CSV column list** specified? | REQ-14 | 8 columns, `OverdueFlag` = Yes/No |
| Q12 | Are **authentication/authorisation** required? | D-07 | None; reviewer code is client-supplied |
| Q13 | Is **`retry_count < 3`** with 1-minute backoff the required retry policy? | REQ-20 | As implemented; exhaustion is silent |

---

## 5. Phase 2 conclusion

- Every one of the 16 brief features maps to concrete code; no feature is missing outright.
- **No requirement failed outright.** Ten are PASS on evidence; ten are PARTIAL.
- Three genuine **gaps** exist relative to the brief's wording: PDF is print-only (REQ-15), history is not retrievable (REQ-16), and the `CORE_BANKING_PUSH` state is unused (REQ-17).
- Seven PARTIAL rows are simply **not yet executed** and can be closed in Phases 4–7 without touching production code.

No source file, configuration file or database record was modified in this phase.

**Next step requires your decision:** provide the official assignment text so the ⚑ rows can be resolved, and authorise an isolated test database (`newgen_loan_test`) so the 5 write-path validations can run without touching your existing records.
