# NewGen Mini Loan Origination System

A compact loan origination system built with **Java 17**, **Spring Boot 4.2**, **JdbcTemplate** and **MySQL 8**.
It covers the full retail loan lifecycle — customer creation, product eligibility, credit decision,
disbursement, Core Banking hand-off and closure — with an HTML/CSS/JavaScript back office.

---

## 1. Features

| Area | What it does |
|---|---|
| Customers | Create, search and retrieve customers; unique 10-digit mobile; age 21–60 enforced |
| Applications | Personal and Education products; `DRAFT` or `SUBMIT`; one customer may hold many applications |
| Eligibility | Amount, tenure, minimum income and FOIR validated against `product_rules` held in the database |
| EMI / FOIR | Reducing-balance EMI (`DECIMAL128`, 2 dp) and FOIR (`(obligations + EMI) / income × 100`, 3 dp) |
| Credit review | Officer approves or rejects an `UNDER_REVIEW` application; row-locked; reviewer, timestamp and remarks stored |
| Disbursement | Only `APPROVED` applications; full approved amount; unique reference; one disbursement per application |
| Core Banking | Outbox-driven scheduled push; idempotent core-banking record; retries with backoff |
| Overdue review | Scheduled daily at 08:00 and on demand; alerts for reviews pending more than 2 days; duplicate alert protection |
| Audit trail | Every status transition written to `application_history` and viewable in the UI |
| Reporting | 10 reports, CSV export and server-side PDF export |
| Utilities | Execution log of background jobs, visible in the Core Banking page |

### Lifecycle

```
DRAFT ──► UNDER_REVIEW ──► APPROVED ──► DISBURSED ──► CORE_BANKING_PUSH ──► EXIT
                │               
                └──────────► REJECTED
```

`CORE_BANKING_PUSH` is the resting state while the Core Banking outbox event is pending.
The application only reaches `EXIT` after the Core Banking record has been created.

---

## 2. Prerequisites

- Java 17 (the project targets 17)
- MySQL 8 running on `localhost:3306`
- No local Maven install needed — the Maven Wrapper is committed

---

## 3. Database setup

Create the schema and the product rules:

```bash
mysql -u root -p -e "CREATE DATABASE newgen_loan CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
mysql -u root -p newgen_loan < docs/schema.sql
```

`docs/schema.sql` contains the DDL for all nine tables plus the two `product_rules` rows
(PERSONAL and EDUCATION). It is generated from the live database, so it always matches the code.

Tables: `customer`, `loan_application`, `product_rules`, `application_history`,
`disbursement`, `ng_core_banking`, `system_alerts`, `utility_run`, `outbox_event`.

---

## 4. Configuration

Database credentials are **not** stored in the repository. They are read from a local `.env` file:

```bash
cp .env.example .env
```

```properties
DB_USERNAME=your_mysql_username
DB_PASSWORD=your_mysql_password
```

`application.properties` imports it and references the two keys:

```properties
spring.config.import=optional:file:./.env[.properties]
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
```

`.env` is ignored by Git. If it is missing, startup fails immediately with an unresolved
placeholder error instead of connecting with the wrong credentials.

---

## 5. Run

```bash
./mvnw spring-boot:run          # Linux / macOS / Git Bash
.\mvnw.cmd spring-boot:run      # Windows CMD / PowerShell
```

Open <http://localhost:8080> for the back office:

| Page | URL |
|---|---|
| Dashboard, Applications, Customers, Credit Review, Reports | `/` |
| Disbursements | `/disbursements.html` |
| Core Banking and utility runs | `/core-banking.html` |

---

## 6. Tests

```bash
./mvnw test
```

Current suite (39 tests, all passing):

| Class | Tests | Covers |
|---|---|---|
| `LoanServiceTest` | 21 | Personal/education eligibility, EMI, FOIR, boundaries, draft vs submit, history, customer reuse, age and DOB rules |
| `RequestValidationTest` | 17 | Bean validation on `CustomerRequest`, `LoanApplicationRequest`, `CreditReviewRequest` |
| `LoanSystemApplicationTests` | 1 | Spring context loads |

An end-to-end regression suite that exercises the running application is included at
[`docs/regression-suite.sh`](docs/regression-suite.sh). It expects the app on `localhost:8081`
and runs 44 checks covering reports, CSV, PDF, rejection, duplicate disbursement, overdue
thresholds and Core Banking completion.

> The Spring context test connects to the configured database. Point it at a scratch database
> if you do not want it touching development data, e.g.
> `SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/newgen_loan_test ./mvnw test`.

---

## 7. Project structure

```
src/main/java/com/newgen/loan/
  LoanSystemApplication.java        entry point
  SchedulingConfig.java             enables @Scheduled
  LoanController.java               dashboard, customers, applications
  LoanService.java                  eligibility, EMI, FOIR, application creation
  LoanRepository.java               JDBC access for applications and customers
  CreditReviewController.java       POST decision
  CreditReviewDetailsController.java GET application details
  CreditReviewService.java          review transaction and history
  DisbursementController.java       POST disbursement
  DisbursementService.java          disbursement, outbox event, CORE_BANKING_PUSH
  CoreBankingController.java        core banking event view
  CoreBankingService.java           scheduled outbox consumer
  OverdueReviewController.java      manual utility trigger
  OverdueReviewService.java         scheduled overdue review
  OverdueReportController.java      overdue CSV export
  ReportController.java             10 report queries
  ReportPdfController.java          server-side PDF export
  ApplicationHistoryController.java audit trail API
  UtilityRunController.java         utility execution log API
  *Request.java                     request records with validation
src/main/resources/static/          HTML, CSS and JavaScript back office
docs/                              audit, traceability, architecture, ER, tests, schema
```

---

## 8. API at a glance

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/dashboard/summary` | Counters and recent applications |
| GET | `/api/dashboard/applications` | All applications |
| GET/POST | `/api/customers` | List / create customer |
| GET | `/api/customers/{id}` | Customer by id |
| GET | `/api/customers/by-mobile/{mobile}` | Duplicate check |
| POST | `/api/applications` | Create application (`DRAFT`/`SUBMIT`) |
| POST | `/api/credit-review/{id}` | Approve or reject |
| GET | `/api/credit-review/{id}/details` | Application details by id |
| GET | `/api/credit-review/by-number/{number}/details` | Details by application number |
| POST | `/api/disbursements/{id}` | Disburse an approved loan |
| GET | `/api/core-banking/events` | Outbox and core banking view |
| POST | `/api/utilities/overdue-review/run` | Run overdue review now |
| GET | `/api/utilities/runs` | Utility execution log |
| GET | `/api/applications/{id}/history` | Audit trail for one application |
| GET | `/api/reports/...` | 10 reports |
| GET | `/api/reports/overdue-applications/export` | Overdue CSV |
| GET | `/api/reports/export/pdf?report=...` | Server-side PDF |

Full request/response documentation: [`docs/API.md`](docs/API.md)

---

## 9. Documentation

| Document | Contents |
|---|---|
| [`docs/01-phase1-project-audit.md`](docs/01-phase1-project-audit.md) | Baseline audit and risk register |
| [`docs/02-phase2-requirement-traceability.md`](docs/02-phase2-requirement-traceability.md) | Requirement matrix (pre-implementation) |
| [`docs/04-traceability-update.md`](docs/04-traceability-update.md) | Updated matrix after gap closure |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Layering, request flow, outbox sequence |
| [`docs/ER-DIAGRAM.md`](docs/ER-DIAGRAM.md) | Entity relationship diagram for all nine tables |
| [`docs/API.md`](docs/API.md) | Endpoint reference |
| [`docs/TEST-REPORT.md`](docs/TEST-REPORT.md) | Unit, integration and regression results |
| [`docs/KNOWN-LIMITATIONS.md`](docs/KNOWN-LIMITATIONS.md) | Deliberate scope limits and open questions |
| [`docs/schema.sql`](docs/schema.sql) | DDL and product rule seed data |

---

## 10. Known limitations

Summarised in [`docs/KNOWN-LIMITATIONS.md`](docs/KNOWN-LIMITATIONS.md). The most relevant:

- No authentication or authorisation; reviewer code is supplied by the client.
- The branch dimension exists in the schema but is not selectable in the UI.
- PDF is now generated server-side; the browser print option is retained.
