# Requirement Traceability — Updated After Gap Closure

Supersedes the statuses in [`02-phase2-requirement-traceability.md`](02-phase2-requirement-traceability.md).
Previous totals: **10 PASS · 10 PARTIAL · 0 FAIL**.
Current totals: **18 PASS · 1 PARTIAL · 0 FAIL**.

| ID | Requirement | Before | Now | Evidence |
|---|---|---|---|---|
| REQ-01 | Customer management | PASS | **PASS** | 5 live negative probes return 400/404 |
| REQ-02 | Loan application creation | PARTIAL (untested) | **PASS** | E2E created a `SUBMIT` application; `DRAFT` covered by `LoanServiceTest` |
| REQ-03 | Personal and education products | PASS | **PASS** | Unit tests assert 12 % and 10 % rates |
| REQ-04 | Product eligibility validation | PARTIAL (untested) | **PASS** | 8 boundary unit tests (min/max amount, min/max tenure, income, FOIR) |
| REQ-05 | EMI calculation | PARTIAL (untested) | **PASS** | Independently verified 4 707.35 and 6 453.44 |
| REQ-06 | FOIR calculation | PARTIAL (untested) | **PASS** | 9.415, 21.511, 29.415 plus exact-limit boundary test |
| REQ-07 | Credit review and decision | PARTIAL (untested) | **PASS** | Approve and reject executed end to end; reviewer and remarks persisted |
| REQ-08 | Loan disbursement | PARTIAL (untested) | **PASS** | Full amount, unique reference, duplicate blocked, outbox created |
| REQ-09 | Core Banking integration | PASS | **PASS** | 3 core records created across runs, no duplicates |
| REQ-10 | Outbox-based processing | PASS | **PASS** | `SKIP LOCKED`, unique `(application_id, event_type)` |
| REQ-11 | Overdue application review | PASS | **PASS** | Threshold proven at 1 / 2 / 3 days; 3-day review flagged only |
| REQ-12 | Automated overdue alerts | PASS | **PASS** | `REVIEW_OVERDUE` created once; second run creates none |
| REQ-13 | Dashboard metrics | PASS | **PASS** | Totals matched direct SQL for applications, disbursements, under review |
| REQ-14 | Reports and CSV exports | PASS | **PASS** | All 10 endpoints 200; CSV headers correct |
| REQ-15 | PDF printing/export | PARTIAL (gap) | **PASS** | Server-side PDF (`%PDF-1.5`, correct title, columns, record count); browser print retained |
| REQ-16 | Application history tracking | PARTIAL (gap) | **PASS** | `GET /api/applications/{id}/history` + History panel; 6-entry chain rendered in the UI |
| REQ-17 | Lifecycle incl. `CORE_BANKING_PUSH` | PARTIAL (gap) | **PASS** | Application rests in `CORE_BANKING_PUSH` while the event is `PENDING`, then `EXIT` only on success |
| REQ-18 | Spring scheduled processing | PASS | **PASS** | Two `@Scheduled` jobs confirmed |
| REQ-19 | Duplicate prevention | PASS | **PASS** | Second disbursement 400 with one row; second utility run creates no alert |
| REQ-20 | Outbox retries | PARTIAL (untested) | **PARTIAL** | Retry and backoff inspected; 3-failure exhaustion still not executed (requires fault injection) |

## Lifecycle now fully exercised

```
CREATE → SUBMIT(UNDER_REVIEW) → APPROVE(APPROVED) → DISBURSE(DISBURSED)
       → CORE_BANKING_PUSH → EXIT
```

Every state in the brief is reached. `CORE_BANKING_PUSH` is observable at rest: immediately
after disbursement the row is `CORE_BANKING_PUSH` with the event `PENDING`.

## New capabilities added

| Capability | Endpoint | UI |
|---|---|---|
| Application audit trail | `GET /api/applications/{id}/history` | History button per row → timeline modal |
| Utility execution log | `GET /api/utilities/runs` | "Background Utility Runs" panel on the Core Banking page |
| Server-side PDF | `GET /api/reports/export/pdf` | "↓ Download PDF" button; print button unchanged |

## Still open

- **Branch selection (Q5)** — unverified against the assignment, documented as a limitation.
- **Authentication (Q12)** — unchanged; out of scope without confirmation.
- **Outbox retry exhaustion** — behaviour is correct (no `EXIT` on failure) but the terminal
  state is not surfaced by an alert.
