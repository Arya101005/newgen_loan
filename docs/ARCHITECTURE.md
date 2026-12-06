# Architecture

## 1. Layers

![Layered architecture](diagram-layers.png)

<details>
<summary>Mermaid source (editable)</summary>

```mermaid
flowchart TD
    UI["Static back office<br/>HTML + CSS + JavaScript"]

    subgraph Web["Controller layer"]
        LC[LoanController]
        CRC[CreditReviewController]
        CDS[CreditReviewDetailsController]
        DC[DisbursementController]
        CBC[CoreBankingController]
        ORC[OverdueReviewController]
        RC[ReportController]
        RPC[ReportPdfController]
        OEC[OverdueReportController]
        AHC[ApplicationHistoryController]
        URC[UtilityRunController]
    end

    subgraph Business["Service layer"]
        LS[LoanService]
        CRS[CreditReviewService]
        DS[DisbursementService]
        CBS[CoreBankingService]
        ORS[OverdueReviewService]
    end

    subgraph Data["Data access layer"]
        LR[LoanRepository]
        JT[JdbcTemplate]
    end

    DB[(MySQL 8<br/>newgen_loan)]

    UI --> Web
    Web --> Business
    Web --> Data
    LS --> LR
    CRS --> JT
    DS --> JT
    CBS --> JT
    ORS --> JT
    RPC --> RC
    LR --> JT
    JT --> DB
```

</details>

Two access styles exist, both predating this work and preserved deliberately:

- `LoanService` goes through `LoanRepository`.
- `CreditReviewService`, `DisbursementService`, `CoreBankingService`, `OverdueReviewService`
  and the read-only controllers use `JdbcTemplate` directly.

All SQL is parameterised; no user input is concatenated into a statement.

## 2. Loan lifecycle

![Loan lifecycle](diagram-lifecycle.png)

<details>
<summary>Mermaid source (editable)</summary>

```mermaid
stateDiagram-v2
    [*] --> DRAFT: action=DRAFT
    [*] --> UNDER_REVIEW: SUBMIT and eligible
    [*] --> REJECTED: SUBMIT and ineligible
    DRAFT --> UNDER_REVIEW: resubmission (new application)
    UNDER_REVIEW --> APPROVED: credit review APPROVE
    UNDER_REVIEW --> REJECTED: credit review REJECT
    APPROVED --> DISBURSED: disbursement
    DISBURSED --> CORE_BANKING_PUSH: outbox event created
    CORE_BANKING_PUSH --> EXIT: core banking record created
    CORE_BANKING_PUSH --> CORE_BANKING_PUSH: push fails, retry (max 3)
    REJECTED --> [*]
    EXIT --> [*]
```

</details>

`CORE_BANKING_PUSH` is written inside the disbursement transaction together with the outbox
event, so an application waits in that state while the event is pending. Only a successful
push moves it to `EXIT`.

## 3. Disbursement and Core Banking sequence

![Disbursement and Core Banking sequence](diagram-sequence.png)

<details>
<summary>Mermaid source (editable)</summary>

```mermaid
sequenceDiagram
    actor Officer
    participant API as DisbursementController
    participant SVC as DisbursementService
    participant DB as MySQL
    participant SCH as CoreBankingService (@Scheduled 10s)

    Officer->>API: POST /api/disbursements/{id}
    API->>SVC: disburseLoan(id)
    SVC->>DB: SELECT ... FOR UPDATE (status must be APPROVED)
    SVC->>DB: INSERT disbursement (unique application_id, unique reference)
    SVC->>DB: UPDATE status = DISBURSED
    SVC->>DB: INSERT application_history (APPROVED -> DISBURSED)
    SVC->>DB: INSERT outbox_event (PENDING, unique app+event_type)
    SVC->>DB: UPDATE status = CORE_BANKING_PUSH
    SVC->>DB: INSERT application_history (DISBURSED -> CORE_BANKING_PUSH)
    SVC-->>API: confirmation
    Note over SVC,DB: single transaction

    SCH->>DB: SELECT ... FOR UPDATE SKIP LOCKED (retry_count < 3)
    SCH->>DB: UPDATE event = PROCESSING
    SCH->>DB: create ng_core_banking row if absent (unique application_id)
    SCH->>DB: UPDATE status = EXIT (only from CORE_BANKING_PUSH/DISBURSED)
    SCH->>DB: INSERT application_history (CORE_BANKING_PUSH -> EXIT)
    SCH->>DB: UPDATE event = SUCCESS
    Note over SCH,DB: on failure: event=FAILED, retry_count+1, retry after 1 minute
```

</details>

## 4. Overdue review

![Overdue review flow](diagram-overdue.png)

<details>
<summary>Mermaid source (editable)</summary>

```mermaid
flowchart LR
    A["@Scheduled cron 0 0 8 * * *<br/>or POST /api/utilities/overdue-review/run"] --> B["INSERT utility_run (RUNNING)"]
    B --> C["COUNT UNDER_REVIEW where DATEDIFF > 2"]
    C --> D["INSERT system_alerts<br/>NOT EXISTS + UNIQUE(application_id, alert_type)"]
    D --> E["UPDATE utility_run SUCCESS<br/>with counts"]
    E --> F["GET /api/utilities/runs"]
```

</details>

## 5. Request handling conventions

| Concern | Approach |
|---|---|
| Validation | Jakarta Bean Validation on request records; failures return HTTP 400 |
| Business errors | `IllegalArgumentException` handled per controller and returned as `{"error": "..."}` |
| Missing records | `404` (`ResponseEntity.notFound()` or `ResponseStatusException`) |
| Transactions | `@Transactional` on application creation, credit review, disbursement, core push and overdue review |
| Concurrency | `SELECT ... FOR UPDATE` on review and disbursement; `FOR UPDATE SKIP LOCKED` on the outbox |
| Duplicate protection | Unique constraints plus status preconditions (see `ER-DIAGRAM.md`) |

## 6. Scheduled jobs

| Job | Trigger | Work |
|---|---|---|
| Core Banking push | `@Scheduled(fixedDelay = 10000)` | One pending/failed event per tick, up to 3 attempts, 1-minute backoff |
| Overdue review | `@Scheduled(cron = "0 0 8 * * *")` | Alerts for reviews pending more than two days |

Both are in-process Spring jobs; no external scheduler is used.
