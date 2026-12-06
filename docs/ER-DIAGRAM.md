# Entity Relationship Diagram

![Entity relationship diagram](er-diagram.png)

Nine tables, all InnoDB / utf8mb4, every column exactly as deployed. The image is rendered
from `schema.sql` — the same DDL the application runs against — by
`python target/make_er.py`, so it can be regenerated after a schema change.

<details>
<summary>Mermaid source (editable; renders only in GitHub / IDE previews)</summary>

```mermaid
erDiagram
    customer ||--o{ loan_application : "applies for"
    customer ||--o{ ng_core_banking  : "pushed for"
    loan_application ||--o{ application_history : "has audit trail"
    loan_application ||--o| disbursement : "disbursed by"
    loan_application ||--o| ng_core_banking : "pushed to core"
    loan_application ||--o{ outbox_event : "emits"
    loan_application ||--o{ system_alerts : "may raise"

    customer {
        bigint customer_id PK
        varchar name "NOT NULL, max 100"
        date date_of_birth "NOT NULL"
        char mobile "NOT NULL, UNIQUE, 10 digits"
        timestamp created_at
    }

    loan_application {
        bigint application_id PK
        varchar application_number "NOT NULL, UNIQUE"
        bigint customer_id FK
        enum product "PERSONAL, EDUCATION"
        varchar branch_code "default CHN001"
        varchar branch_name "default Chennai Main Branch"
        decimal requested_amount "14,2 NOT NULL"
        int tenure_months "NOT NULL"
        decimal monthly_income "14,2 NOT NULL"
        decimal existing_monthly_obligations "14,2 default 0"
        decimal annual_interest_rate "6,3 NOT NULL"
        decimal proposed_emi "14,2"
        decimal foir_percentage "7,3"
        tinyint eligible "default 0"
        text eligibility_reasons
        enum status "DRAFT..EXIT"
        timestamp created_at
        datetime submitted_at
        datetime decided_at
        varchar reviewer_code
        varchar decision_reason "max 500"
    }

    product_rules {
        varchar product PK
        decimal min_amount
        decimal max_amount
        int min_tenure
        int max_tenure
        decimal min_income
        decimal annual_interest_rate
        decimal max_foir "default 50.00"
        tinyint allow_co_borrower
        tinyint active "default 1"
    }

    application_history {
        bigint history_id PK
        bigint application_id FK
        varchar action "max 50"
        varchar old_status "nullable"
        varchar new_status "NOT NULL"
        varchar performed_by "max 60"
        datetime performed_at
        varchar remarks "max 500"
    }

    disbursement {
        bigint disbursement_id PK
        bigint application_id FK "UNIQUE"
        varchar reference "UNIQUE, max 60"
        decimal amount "14,2"
        datetime disbursed_at
    }

    ng_core_banking {
        bigint core_id PK
        bigint customer_id FK
        bigint application_id FK "UNIQUE"
        varchar customer_name
        varchar address "default NOT PROVIDED"
        date date_of_birth
        varchar kyc_details "default PENDING - SIMULATED"
        decimal approved_amount
        decimal disbursed_amount
        date disbursed_date
        datetime pushed_at
    }

    system_alerts {
        bigint alert_id PK
        bigint application_id FK
        varchar alert_type "max 40"
        datetime created_at
    }

    utility_run {
        bigint run_id PK
        varchar utility_name "max 60"
        datetime started_at
        datetime completed_at
        varchar result "max 30"
        int applications_processed "default 0"
        int alerts_created "default 0"
        varchar error_message "max 1000"
    }

    outbox_event {
        bigint event_id PK
        bigint application_id FK
        varchar event_type "max 50"
        json payload
        varchar status "PENDING, PROCESSING, SUCCESS, FAILED"
        int retry_count "default 0, >= 0"
        datetime created_at
        datetime next_attempt_at
        datetime processed_at
        varchar error_message "max 1000"
    }
```

</details>

## Duplicate-protection constraints

| Table | Constraint | Prevents |
|---|---|---|
| `customer` | `UNIQUE(mobile)` | Duplicate customers |
| `loan_application` | `UNIQUE(application_number)` | Duplicate application numbers |
| `disbursement` | `UNIQUE(application_id)` | Double disbursement of one loan |
| `disbursement` | `UNIQUE(reference)` | Duplicate payment references |
| `ng_core_banking` | `UNIQUE(application_id)` | Duplicate Core Banking records |
| `outbox_event` | `UNIQUE(application_id, event_type)` | Duplicate push events |
| `outbox_event` | `CHECK(status IN (...))`, `CHECK(retry_count >= 0)` | Invalid event state |
| `system_alerts` | `UNIQUE(application_id, alert_type)` | Duplicate overdue alerts |

`product_rules` and `utility_run` are standalone reference / audit tables with no foreign keys.

## Indexes

| Table | Index | Supports |
|---|---|---|
| `loan_application` | `(status, submitted_at)` | Overdue review, reports |
| `loan_application` | `(customer_id, product, status)` | Customer history, pipeline |
| `application_history` | `(application_id)` | History retrieval |
| `outbox_event` | `(status, next_attempt_at)` | Scheduler polling |
