# Phase 1 — Non-Destructive Project Audit

**Project:** NewGen Mini Loan Origination System
**Location:** `D:\Arya\newgen\loan-system`
**Audit date:** 06 December 2026
**Audit type:** Read-only inspection + non-destructive runtime probing
**Code changes made:** **None.** This document is the only file created.

---

## 1. Method and evidence sources

| Source | How it was used |
|---|---|
| All 19 main Java sources | Read in full and inspected for behaviour (not just presence) |
| 5 static frontend files | Read; endpoints, guards and report wiring traced |
| `pom.xml`, wrapper, `.gitignore` | Inspected |
| MySQL `newgen_loan` | `SHOW CREATE TABLE`, counts and integrity `SELECT`s (no writes) |
| Running application on `:8080` | GET requests + **deliberately invalid** POST requests that fail validation before any write |
| Git | `git ls-files`, `git status -sb`, `git rev-list` |

Row counts before and after every negative-path probe were identical:
`customer=5, loan_application=5, application_history=16`. **No data was created, modified or deleted.**

---

## 2. Verified environment

| Item | Observed value | Status |
|---|---|---|
| Java | 17.0.12 LTS, `JAVA_HOME=C:\Program Files\Java\jdk-17` | PASS |
| Maven Wrapper | wrapper 3.3.4 → Maven 3.10.2 (distribution cached) | PASS |
| Spring Boot parent | 4.2.0 (present in local `.m2`) | PASS |
| MySQL | 8.0.43 reachable at 127.0.0.1:3306 | PASS |
| Database | `newgen_loan` exists with exactly 9 tables | PASS |
| Port 8080 | Occupied by a running `java` process (PID 19608, started 06-12-2026 11:33) | PASS (app already running) |
| Live check | `GET /` → 200, `GET /api/dashboard/summary` → valid JSON | PASS |

> Because a live instance is already running from `target/classes`, **`mvn clean` must not be run** — it would delete the static resources and classes that the running application serves. This is recorded as a constraint for Phase 3.

---

## 3. Project inventory

### 3.1 Source code

| Area | Files | Lines |
|---|---|---|
| Main Java (single package `com.newgen.loan`) | 19 | 2 081 |
| Test Java | 1 (`LoanSystemApplicationTests`) | 13 |
| Static frontend | 5 (`index.html`, `disbursements.html`, `core-banking.html`, `script.js`, `style.css`) | 4 026 |
| Resources | `application.properties`, `reports.sql` (reference SQL only, never executed) | 2 |

Largest units: `LoanRepository` 309, `LoanService` 277, `ReportController` 255, `LoanController` 208, `CoreBankingService` 185.

### 3.2 Implemented modules

1. Customer management (create, list, search, get by id, get by mobile).
2. Loan application creation with `DRAFT` / `SUBMIT` actions.
3. Product rules loaded from the database (PERSONAL, EDUCATION).
4. Eligibility validation (amount, tenure, income, FOIR).
5. EMI — reducing-balance, `DECIMAL128`, scale 2.
6. FOIR — `(existing obligations + EMI) / income × 100`, scale 3.
7. Credit review with row lock, status guard, reviewer fields and history.
8. Disbursement — full approved amount, unique reference, history, outbox event.
9. Outbox + Core Banking push, retries, idempotent core record creation.
10. Overdue review utility (`@Scheduled` 08:00 + manual trigger endpoint) writing `utility_run` and `system_alerts`.
11. Dashboard metrics + recent applications.
12. Ten report endpoints + overdue CSV export.
13. Browser print stylesheet used as PDF export.
14. Application history at every transition.

### 3.3 Exposed endpoints (21)

| Method | Path |
|---|---|
| GET | `/api/dashboard/summary`, `/api/dashboard/applications` |
| GET | `/api/customers`, `/api/customers/{id}`, `/api/customers/by-mobile/{mobile}` |
| POST | `/api/customers` |
| POST | `/api/applications` |
| POST | `/api/credit-review/{applicationId}` |
| GET | `/api/credit-review/{applicationId}/details`, `/api/credit-review/by-number/{number}/details` |
| POST | `/api/disbursements/{applicationId}` |
| GET | `/api/core-banking/events` |
| POST | `/api/utilities/overdue-review/run` |
| GET | `/api/reports/applications`, `/product-pipeline`, `/branch-summary` |
| GET | `/api/reports/disbursements/{daily\|monthly\|quarterly\|branch}` |
| GET | `/api/reports/overdue-reviews`, `/customers-without-disbursement`, `/repeat-applicants` |
| GET | `/api/reports/overdue-applications/export` (CSV) |

### 3.4 Database as built

All 9 tables present. Constraints confirmed:

- `customer.mobile` — UNIQUE
- `loan_application.application_number` — UNIQUE; FK → `customer`; indexes on `(status, submitted_at)` and `(customer_id, product, status)`
- `disbursement.application_id` — UNIQUE; `reference` — UNIQUE; FK → `loan_application`
- `ng_core_banking.application_id` — UNIQUE; FKs to application and customer
- `outbox_event.(application_id, event_type)` — UNIQUE; `status` CHECK; `retry_count ≥ 0` CHECK
- `system_alerts.(application_id, alert_type)` — UNIQUE
- `application_history`, `utility_run`, `product_rules` — PKs present

`product_rules` seeded for both products, `active = 1`:

| Product | Amount | Tenure | Min income | Rate | Max FOIR |
|---|---|---|---|---|---|
| PERSONAL | 50 000 – 500 000 | 12 – 60 | 20 000 | 12.000 % | 50.00 |
| EDUCATION | 100 000 – 1 000 000 | 12 – 84 | 15 000 | 10.000 % | 50.00 |

### 3.5 Current data

5 customers, 5 applications (3 REJECTED, 2 EXIT), 2 disbursements, 2 core-banking records, 2 outbox events (both SUCCESS), 4 utility runs, 16 history rows, 0 open alerts.

Integrity probes (all returned **0** violations):

duplicate mobile · duplicate application number · duplicate disbursement per application · duplicate core-banking row per application · orphaned disbursement · orphaned outbox · orphaned history · `DISBURSED`/`EXIT` without a disbursement · disbursed application with a non-progressed status · applications lacking a `CREATE` history row.

---

## 4. Module audit

| Module | Current implementation | Finding | Risk | Classification | Recommendation |
|---|---|---|---|---|---|
| Customer management | `LoanController` + `LoanRepository`; mobile validated `\d{10}`, DOB not in future, age 21–60, duplicate mobile rejected | All negative paths verified live: duplicate mobile → 400, age 20 → 400, future DOB → 400, malformed mobile → 400, unknown id → 404. `by-mobile` returns `found:false` correctly | Low | **PASS** | None |
| Customer update / delete | Not implemented | Assignment wording not yet confirmed | Unknown | **NOT VERIFIED** | Confirm whether the assignment requires edit/delete before any change |
| Duplicate customer prevention | Pre-check by mobile **and** UNIQUE index; loan creation reuses existing `customer_id` and reports `customerReused` | Verified: existing mobile 9876543210 found; duplicate create rejected | Low | **PASS** | None |
| Multiple applications per customer | No unique constraint on `customer_id`; documented and used | Data confirms customer 1 has 2 applications; Repeat Applicants report returns it | Low | **PASS** | None |
| Loan application create | `LoanService.createApplication`, `@Transactional`, product/action whitelisted | Invalid product → 400, invalid action → 400, negative/zero amount → 400, blank name → 400 | Low | **PASS** (negative paths) / **NOT VERIFIED** (success path — needs a DB write) | Authorise an isolated test DB to run success paths |
| Product rules | Loaded per request from `product_rules` where `active = 1` | Rows exist for both products, so the `queryForMap` path is safe today. If a product were ever deactivated, this becomes an unhandled `EmptyResultDataAccessException` → HTTP 500 | Medium | **WARNING** | Note only; no change proposed |
| Eligibility validation | amount / tenure / income / FOIR vs DB rules, all reasons accumulated | Logic is sound; boundary behaviour (exactly min/max) not yet executed | Low | **NOT VERIFIED** | Covered by Phase 4/6 boundary tests |
| EMI calculation | Reducing balance, `DECIMAL128`, `HALF_UP` scale 2 | Correct formula; neighbourhood of zero rate (fixed at 12 %/10 %) means `factor − 1 ≠ 0` | Low | **PASS** (by inspection) | Numeric verification in Phase 4 |
| FOIR calculation | `(obligations + EMI) × 100 / income`, scale 3; fails when `> max_foir` | Exact-50.000 case passes the limit (uses `>`), needs confirmation against assignment wording | Low | **NOT VERIFIED** (boundary) | Phase 6 boundary test |
| Credit review | `CreditReviewService`, `SELECT … FOR UPDATE`, requires `UNDER_REVIEW`, writes reviewer/decided_at/reason + history | Verified: wrong status → 400, missing application → 400, invalid decision → 400. Repeated approval is blocked by the status guard | Low | **PASS** (negative) / **NOT VERIFIED** (approve/reject success) | Phase 5/7 with authorised data |
| Reviewer identity | Client-supplied `reviewerCode`; UI hardcodes `OFFICER001` | Identity is not authenticated; anyone can claim any reviewer code | Medium | **WARNING** | Document as a limitation (no auth layer exists) |
| Disbursement | `DisbursementService`, `@Transactional`, `FOR UPDATE`, requires `APPROVED`, unique reference, outbox insert, history | Verified: non-approved → 400, missing app → 400. Double disbursement blocked by status guard + UNIQUE `application_id` | Low | **PASS** (negative) / **NOT VERIFIED** (success) | Phase 5/7 with authorised data |
| Outbox | `outbox_event` with UNIQUE `(application_id, event_type)`, CHECK constraints, backoff columns | Two events processed to SUCCESS with core-banking rows created | Low | **PASS** | None |
| Core Banking push | `@Scheduled(fixedDelay = 10 000)`, `FOR UPDATE SKIP LOCKED`, `retry_count < 3`, 1-minute backoff, idempotent insert check + UNIQUE key | Runtime evidence: 2 events SUCCESS, 2 core records, no duplicates. Attempts stop silently at `retry_count = 3` — no alert or dead-letter view | Medium | **PASS** / **WARNING** (exhaustion is invisible) | Document; consider a stuck-event alert only if the assignment requires it |
| Core push rollback | `catch (Exception)` inside `@Transactional` updates the event to `FAILED` and lets the transaction commit | A failure *after* a successful insert could commit partial work; self-heals on retry because of the idempotency check | Low | **NOT VERIFIED** (theoretical) | Record as a known limitation |
| Overdue review utility | `@Scheduled(cron = "0 0 8 * * *")` + `POST /api/utilities/overdue-review/run`; threshold `DATEDIFF > 2`; `NOT EXISTS` + UNIQUE alert key; `utility_run` audit row | `utility_run` history proves idempotency: run 3 processed 1 / created 1 alert, run 4 processed 1 / created 0 | Low | **PASS** | None |
| Alert de-duplication | UNIQUE `(application_id, alert_type)` + `NOT EXISTS` | Two layers of protection; direct evidence in `utility_run` | Low | **PASS** | None |
| Overdue boundaries | `> 2` days = overdue, exactly 2 = not overdue — identical in utility, Report 5 and CSV | Consistent across all three implementations | Low | **PASS** (consistency) / **NOT VERIFIED** (date-boundary execution) | Phase 6 |
| Dashboard | `LoanController` + `LoanRepository` aggregates | `GET` 200. `approved` counts APPROVED+DISBURSED+CORE_BANKING_PUSH+EXIT; `disbursed` counts disbursement rows, not applications | Low | **PASS** (works) / **WARNING** (semantics) | Confirm definition against the assignment |
| Reports | `ReportController` (10 endpoints) + `OverdueReportController` | All 10 returned 200 with real data; SQL matches `reports.sql`; invalid date → 400; reversed range → empty list (not an error) | Low | **PASS** | Note: reversed range returns `[]`, confirm that is acceptable |
| Branch dimension | `branch_code` / `branch_name` exist with defaults `CHN001` / `Chennai Main Branch` and are **never set by any code path** | Report 3 and Report 4D can only ever show one branch; all 5 applications report `CHN001` | Medium | **WARNING** | Confirm whether the assignment requires branch selection |
| CSV export (overdue) | `OverdueReportController`; quotes and escapes text fields | Verified live: `text/csv`, `attachment; filename=pending_reviews.csv`, header-only body for an empty set | Low | **PASS** | Fields are quoted but spreadsheet formula prefixes (`=`, `+`, `-`, `@`) are not neutralised | 
| CSV formula injection | — | Name/product/submitted-at are attacker-influenced strings written into CSV | Low | **WARNING** | Document only; assignments rarely require mitigation |
| PDF export | `index.html` print stylesheet + `window.print()` | Browser print-to-PDF, not a generated PDF file | Low | **WARNING** | Confirm the assignment accepts print-to-PDF |
| Application history | Written on create, submit, review, disburse, core push | 16 rows, 0 orphans, every application has a `CREATE` row | Low | **PASS** | None |
| Lifecycle status `CORE_BANKING_PUSH` | Present in the enum, never assigned; flow is `DISBURSED → EXIT` with the action named `CORE_BANKING_PUSH` | 0 rows in that status. If the assignment mandates that intermediate state, the implementation does not match | Medium | **WARNING** (requirement mismatch) | Confirm assignment wording before considering any change |
| Frontend | 3 pages, shared sidebar, search/filter, forms, CSV download, print | Navigation links verified; submit button disabled during POST (double-click guard); review remarks required client-side | Low | **PASS** | Minor: cramped markup on `index.html` line 28 |
| Automated tests | `LoanSystemApplicationTests.contextLoads` only | 1 smoke test; **no** unit or integration tests for any service, repository or endpoint | High (for grading) | **WARNING** | Add tests in a separate, non-invasive location in a later phase |
| Global exception handling | Per-controller `@ExceptionHandler(IllegalArgumentException)`; no `@ControllerAdvice` | Two different error body shapes: `{"error": "…"}` and Spring's default `{timestamp,status,error,trace}` | Medium | **WARNING** | Document; a single advice class would be a code change requiring approval |

---

## 5. Defect and risk register

| ID | Severity | Type | Description | Impact | Proposed correction (not applied) |
|---|---|---|---|---|---|
| D-01 | **High** (security) | Config | `application.properties` contains a hard-coded database username/password and is **tracked in Git and already pushed** (`HEAD == origin/main`) | Credentials are public in the repository history | Move to a local, ignored file (e.g. `application-local.properties`) and rotate. Requires approval + a Git history decision |
| D-02 | **High** (submission) | Repo | No `README.md` exists. `HELP.md` is Spring Initializr boilerplate and is git-ignored | Clone gives no setup or usage guidance | Create `README.md` in Phase 10 |
| D-03 | **High** (submission) | Repo | No DDL/schema script or seed data in the repository. The 9 tables exist only in the live MySQL instance | A fresh clone **cannot** be built and run — Phase 11's "clone and build" criterion fails today | Export schema (+ the two `product_rules` rows) as a new `.sql` file in Phase 10 |
| D-04 | Medium | Code | Stack traces are returned in JSON error bodies (`"trace": "org.springframework…"`) | Internal package/class names and framework internals leak to clients | DevTools sets `include-stacktrace=always`; disabling it in production packaging is a config change |
| D-05 | Medium | Code | `CustomerRequest.name` has no `@Size(max = 100)` while `loan_application.name` does; DB column is `varchar(100)` | A 101+ character name would produce a data-truncation error → HTTP 500 instead of 400 | Add `@Size(max = 100)` — code change, needs approval |
| D-06 | Medium | Code | Customer de-duplication in `LoanService` is check-then-insert without a lock | Two simultaneous submissions with the same new mobile: second one hits the UNIQUE index → unhandled `DuplicateKeyException` → 500 rather than a friendly 400 | Catch `DuplicateKeyException` and re-resolve the customer — code change, needs approval |
| D-07 | Medium | Code | No authentication or authorisation on any endpoint, including the mutating `POST /api/utilities/overdue-review/run` | Any local caller can trigger utilities and decisions | Out of scope unless the assignment requires it |
| D-08 | Medium | Code | `branch_code` / `branch_name` are never populated | Branch reports are effectively single-valued | Confirm requirement first |
| D-09 | Medium | Code | `CORE_BANKING_PUSH` status is never used | Possible requirement mismatch in the lifecycle | Confirm requirement first |
| D-10 | Low | Code | `System.out` / `System.err` used instead of a logger | No structured logging, no log levels | Cosmetic unless the assignment requires logging |
| D-11 | Low | Code | Dates leave the API as UTC-shifted ISO strings (e.g. `2005-12-05T18:30:00.000Z` for a `2005-12-06` DOB) | Renders correctly in IST, off by one day in other client timezones | Document as a limitation |
| D-12 | Low | Code | No pagination on application/customer listings | Slow responses on large datasets | Out of scope unless required |
| D-13 | Low | Code | Services call `JdbcTemplate` directly, bypassing `LoanRepository` | Layering is inconsistent with the stated architecture | Style only; no functional impact |
| D-14 | Low | Test | Only `contextLoads` exists; `target/` has no `surefire-reports`, so `mvn test` has never completed here | Assignment's testing evidence is absent | Phase 4/5 to create tests in new files |

> **Note on D-03:** `newgen_loan` is the only source of truth for the schema. Any future `DROP`/recreate would destroy an unreproducible design. Back up the DDL before Phase 10.

---

## 6. Runtime evidence collected

**GET surface (all exercised live)**

| Endpoint | Result |
|---|---|
| `/api/dashboard/summary` | 200, valid aggregate JSON |
| `/api/dashboard/applications` | 200 |
| `/api/customers`, `/api/customers/1`, `/api/customers/9999` | 200 / 200 / 404 |
| `/api/customers/by-mobile/9876543210`, `/12345` | 200 `found:true` / 400 |
| `/api/credit-review/1/details` | 200 |
| `/api/credit-review/by-number/NOPE/details` | 404 (leaks stack trace — D-04) |
| `/api/core-banking/events` | 200, 2 events |
| 10 report endpoints | 200 with real data |
| `/api/reports/overdue-applications/export` | 200, `text/csv`, attachment header |
| `…/disbursements/daily?fromDate=notadate` | 400 |

**Negative write paths (15 probes, zero rows created)**

negative/zero amount · invalid product · invalid action · malformed mobile · blank name · duplicate mobile · age 20 · future DOB · review of non-`UNDER_REVIEW` · review of missing application · invalid decision · disbursement of non-`APPROVED` · disbursement of missing application → **all returned 400 with no side effects.**

---

## 7. Phase 1 conclusion

**No functional defect was proven by execution.** Every negative path behaves correctly, the database is internally consistent, and duplicate financial processing is blocked at both the application and the schema level.

Three items block submission readiness and are **not code defects**:

1. **D-02** — no README.
2. **D-03** — no schema/seed script, so a clone cannot run.
3. **D-14** — no meaningful automated tests.

Two items need your decision before any code is touched: **D-01** (credentials already published) and **D-09** (`CORE_BANKING_PUSH` lifecycle state unused).

No file in `src/`, `pom.xml` or the database was modified during this phase.
