# API Reference

Base URL: `http://localhost:8080`
All requests and responses are `application/json` unless stated otherwise.

Error convention: validation and business-rule failures return HTTP 400 with `{"error": "message"}`.
Missing records return 404.

---

## Dashboard

### `GET /api/dashboard/summary`

```json
{
  "totalApplications": 5,
  "underReview": 0,
  "approved": 2,
  "disbursed": 2,
  "recentApplications": [
    { "applicationNumber": "NG…", "customerName": "…", "product": "PERSONAL",
      "amount": 2033000.00, "status": "REJECTED" }
  ]
}
```

`approved` counts `APPROVED`, `DISBURSED`, `CORE_BANKING_PUSH` and `EXIT`.
`disbursed` counts disbursement transactions, not applications.

### `GET /api/dashboard/applications`

```json
{ "applications": [ { "applicationNumber": "NG…", "customerName": "…", "mobile": "…",
  "product": "PERSONAL", "amount": 100000.00, "tenure": 24,
  "status": "EXIT", "createdAt": "2026-12-06T17:36:26" } ] }
```

---

## Customers

### `GET /api/customers?search=`

Optional `search` matches id, name or mobile.

```json
{ "totalCustomers": 5, "customers": [ { "customerId": 1, "name": "…",
  "dateOfBirth": "2005-10-09T18:30:00.000Z", "mobile": "9677102523" } ] }
```

### `GET /api/customers/{id}`

`200` with the customer object, `404` if not found.

### `GET /api/customers/by-mobile/{mobile}`

```json
{ "found": true, "customer": { "...": "..." }, "message": "Existing customer found" }
```

`found: false` when unknown. A mobile that is not exactly 10 digits returns `400`.

### `POST /api/customers`

```json
{ "name": "Customer Name", "dateOfBirth": "1995-05-05", "mobile": "9876543210" }
```

`201` with `{"message","customerId","name","dateOfBirth","mobile"}`.
`400` for: duplicate mobile, age outside 21–60, future date of birth, invalid mobile.

---

## Loan applications

### `POST /api/applications`

```json
{
  "name": "Customer Name",
  "dateOfBirth": "1995-05-05",
  "mobile": "9876543210",
  "product": "PERSONAL",
  "requestedAmount": 100000,
  "tenureMonths": 24,
  "monthlyIncome": 50000,
  "existingMonthlyObligations": 0,
  "action": "SUBMIT"
}
```

| Field | Rules |
|---|---|
| `name` | required, max 100 |
| `dateOfBirth` | must be in the past; required only when the mobile is new |
| `mobile` | required, exactly 10 digits |
| `product` | `PERSONAL` or `EDUCATION` |
| `requestedAmount` | > 0 |
| `tenureMonths` | ≥ 1 |
| `monthlyIncome` | > 0 |
| `existingMonthlyObligations` | ≥ 0 |
| `action` | `DRAFT` or `SUBMIT` |

`201`:

```json
{ "applicationId": 8, "applicationNumber": "NGFF4001A7025D4A50", "customerId": 8,
  "customerReused": false, "product": "PERSONAL", "status": "UNDER_REVIEW",
  "eligible": true, "emi": 8303.58, "foir": 22.173, "interestRate": 12.000,
  "eligibilityReasons": "All eligibility rules passed", "message": "New customer and loan application created successfully" }
```

`SUBMIT` yields `UNDER_REVIEW` when eligible, otherwise `REJECTED` with the reasons.
`DRAFT` always yields `DRAFT`. An existing mobile reuses the customer record.

---

## Credit review

### `POST /api/credit-review/{applicationId}`

```json
{ "reviewerCode": "OFFICER001", "decision": "APPROVE", "decisionReason": "Verified" }
```

`decision` must be `APPROVE` or `REJECT`. `200`:

```json
{ "applicationId": 8, "previousStatus": "UNDER_REVIEW", "newStatus": "APPROVED",
  "decision": "APPROVE", "reviewerCode": "OFFICER001",
  "message": "Credit review completed successfully" }
```

`400` when the application is not `UNDER_REVIEW` or does not exist.

### `GET /api/credit-review/{applicationId}/details`
### `GET /api/credit-review/by-number/{applicationNumber}/details`

`200` with the full assessment (`amount`, `tenure`, `monthlyIncome`, `emi`, `foir`,
`annualInterestRate`, `eligible`, `eligibilityReasons`, `status`), `404` if not found.

---

## Disbursement

### `POST /api/disbursements/{applicationId}`

No body. `200`:

```json
{ "applicationId": 8, "applicationNumber": "NG…", "customerName": "Gap Closure User",
  "disbursedAmount": 250000.00, "reference": "NG-DISB-C9B1A7AD54C34E20",
  "disbursedAt": "2026-12-06T14:06:43.622Z", "status": "CORE_BANKING_PUSH",
  "coreBankingEvent": "PENDING", "message": "Loan disbursed successfully" }
```

`status` reports the application's current state, which is `CORE_BANKING_PUSH`
while the Core Banking event is pending.
`400` when the application is not `APPROVED` (including repeated disbursement).

---

## Application history (new)

### `GET /api/applications/{applicationId}/history`

Ordered chronologically by `performed_at`, then `history_id`.

```json
{
  "applicationId": 8,
  "totalEntries": 6,
  "history": [
    { "historyId": 17, "action": "CREATE", "previousStatus": null,
      "newStatus": "DRAFT", "performedBy": "CUSTOMER",
      "performedAt": "2026-12-06T19:36:41.000+00:00",
      "remarks": "Loan application created" }
  ]
}
```

`404` when the application does not exist. An application with no entries returns
`200` and an empty `history` array.

---

## Core Banking and utilities

### `GET /api/core-banking/events`

```json
{ "totalEvents": 2, "events": [ { "event_id": 4, "application_id": 8,
  "application_number": "NG…", "customer_name": "…", "event_type": "CORE_BANKING_PUSH",
  "event_status": "SUCCESS", "retry_count": 0, "created_at": "…", "processed_at": "…",
  "next_attempt_at": "…", "error_message": null,
  "disbursement_reference": "…", "disbursed_amount": 250000.00,
  "disbursed_at": "…", "core_id": 4, "application_status": "EXIT" } ] }
```

### `POST /api/utilities/overdue-review/run`

```json
{ "runId": 5, "utility": "OVERDUE_REVIEW", "result": "SUCCESS",
  "applicationsProcessed": 0, "alertsCreated": 0,
  "message": "Overdue review completed successfully" }
```

### `GET /api/utilities/runs?limit=20` (new)

Read-only execution log, newest first. `limit` is clamped to 1–200, default 20.

```json
{ "totalRuns": 1, "runs": [ { "runId": 5, "utilityName": "OVERDUE_REVIEW",
  "startedAt": "2026-12-06T14:07:27.000+00:00", "completedAt": "…",
  "result": "SUCCESS", "applicationsProcessed": 0, "alertsCreated": 0,
  "errorMessage": null } ] }
```

---

## Reports

| Endpoint | Parameters |
|---|---|
| `GET /api/reports/applications` | `product`, `status` (optional) |
| `GET /api/reports/product-pipeline` | – |
| `GET /api/reports/branch-summary` | – |
| `GET /api/reports/disbursements/daily` | `fromDate`, `toDate` (ISO date, required) |
| `GET /api/reports/disbursements/monthly` | `fromDate`, `toDate` |
| `GET /api/reports/disbursements/quarterly` | `fromDate`, `toDate` |
| `GET /api/reports/disbursements/branch` | `fromDate`, `toDate` |
| `GET /api/reports/overdue-reviews` | – |
| `GET /api/reports/customers-without-disbursement` | – |
| `GET /api/reports/repeat-applicants` | – |

All return a JSON array of rows.

### `GET /api/reports/overdue-applications/export`

`text/csv`, `attachment; filename=pending_reviews.csv`.
Columns: `Application ID, Application Number, Customer Name, Product, Requested Amount,
Submitted At, Days Pending, OverdueFlag` (Yes/No). Contains all pending reviews, flagged.

### `GET /api/reports/export/pdf?report={key}&product=&status=&fromDate=&toDate=` (new)

Server-side PDF, `application/pdf`, `attachment; filename="{key}_{date}.pdf"`.

`report` accepts the ten keys above (`applications`, `product-pipeline`, `branch-summary`,
`daily-disbursements`, `monthly-disbursements`, `quarterly-disbursements`,
`branch-disbursements`, `overdue-reviews`, `customers-without-disbursement`,
`repeat-applicants`). Unknown keys return `400 {"error":"Unknown report: …"}`.

The PDF contains the system and report title, generated timestamp, record count, period,
a table that repeats its header on every page, and page numbers. The queries are the same
ones that back the JSON endpoints, so the PDF always matches the screen.

---

## Status codes used

| Code | Meaning |
|---|---|
| 200 | Success |
| 201 | Application or customer created |
| 400 | Validation failure or business rule violation |
| 404 | Record not found |
| 405 | Method not allowed |
| 500 | Unexpected error |
