# Change Record — D-01 (credentials → `.env`) and D-09 (`CORE_BANKING_PUSH`)

**Date:** 06 December 2026
**Approved by:** project owner (explicit authorisation for D-01 and D-09 only)
**Files changed:** 3 modified, 2 added. No other file touched.

---

## 1. D-01 — database credentials moved out of version control

### What changed

| File | Change |
|---|---|
| `src/main/resources/application.properties` | Credentials replaced with `${DB_USERNAME}` / `${DB_PASSWORD}`; added `spring.config.import=optional:file:./.env[.properties]` |
| `.gitignore` | Added a "Local environment (secrets - never commit)" block ignoring `.env` and `.env.local` |
| `.env` (new, **ignored**) | Holds the two values your app already used |
| `.env.example` (new, tracked) | Placeholder template documenting the two required keys |

```properties
# before
spring.datasource.username=<user>
spring.datasource.password=<value>

# after
spring.config.import=optional:file:./.env[.properties]
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
```

No new dependency was added: `spring.config.import` with the `[.properties]` extension hint loads an extension-less `.env` file natively.

### Behaviour

- `spring.datasource.url` is unchanged (not a secret).
- If `.env` is missing, startup fails immediately with an unresolved-placeholder error rather than silently connecting as the wrong user.
- `file:./.env` is resolved from the working directory, which is the project root for `.\mvnw.cmd spring-boot:run`.

### Residual risk (not fixed, needs your decision)

The credential is **still present in the already-published commit** `64995b8` on `origin/main`. This change stops further exposure but does not scrub history. Options: rotate the MySQL password, or rewrite history and force-push (destructive; not done).

---

## 2. D-09 — `CORE_BANKING_PUSH` is now a real lifecycle stage

> **Superseded (06 Dec 2026):** the first implementation of D-09 made
> `CORE_BANKING_PUSH` a transition *inside* the Core Banking transaction, so it was
> never observable at rest. Task 1 of the gap-closure brief required the application
> to wait in that state while the outbox event is pending, so the transition now
> happens in `DisbursementService` and the core push only performs
> `CORE_BANKING_PUSH → EXIT`. See [`04-traceability-update.md`](04-traceability-update.md)
> and [`TEST-REPORT.md`](TEST-REPORT.md) for the verified behaviour.

### What changed

`CoreBankingService.processPendingEvents()` previously jumped straight to `EXIT`:

```
UPDATE ... SET status = 'EXIT' WHERE status = 'DISBURSED'
if (updated == 1) -> 1 history row: DISBURSED -> EXIT  (action CORE_BANKING_PUSH)
```

It now performs the documented two-step transition inside the same transaction:

```
DISBURSED -> CORE_BANKING_PUSH   (guarded by status = 'DISBURSED')
   history: DISBURSED -> CORE_BANKING_PUSH
CORE_BANKING_PUSH -> EXIT        (guarded by status = 'CORE_BANKING_PUSH')
   history: CORE_BANKING_PUSH -> EXIT
```

### Why this shape

- **Atomic.** Both updates run inside the existing `@Transactional` method, so an application can never come to rest in the intermediate state — no new stuck-state failure mode.
- **Observably unchanged.** Final status is still `EXIT`, one outbox event still becomes `SUCCESS`, one core-banking row is still created. Dashboard counts, reports and all existing reads are unaffected.
- **Idempotent as before.** The original `DISBURSED` guard is preserved: a re-delivered event for an application already past `DISBURSED` changes nothing.
- No schema change: `CORE_BANKING_PUSH` was already in the `status` ENUM.

The only observable difference is one extra `application_history` row per application. `application_history` has no read path in the application, so nothing downstream is affected.

---

## 3. Verification performed

Verified in an isolated copy, **not** against the running instance:

- Test database `newgen_loan_test` created from the live schema (`mysqldump --no-data`) plus the two `product_rules` rows.
- Project copied to `target/verify` (git-ignored, off the live classpath), so `target/classes` of the running app was never rewritten or deleted.
- Built with the Maven Wrapper; ran on port `8081` pointed at the test database.

| Check | Result |
|---|---|
| `mvnw package` | **BUILD SUCCESS** (53 s) |
| `LoanSystemApplicationTests.contextLoads` | **Tests run: 1, Failures: 0, Errors: 0** — and it connects using the `.env` credentials, proving the import works |
| App start | `Started LoanSystemApplication`, Tomcat on 8081, HTTP 200 |
| `POST /api/applications` (valid) | 201 → `UNDER_REVIEW`, `eligible: true`, EMI `4707.35`, FOIR `9.415` |
| `POST /api/credit-review/6` APPROVE | `UNDER_REVIEW → APPROVED`, reviewer + reason persisted |
| `POST /api/disbursements/6` | 200 → `DISBURSED`, reference `NG-DISB-…`, outbox `PENDING` |
| Scheduler (≤ 13 s) | event `SUCCESS`, `retry_count 0`, one `ng_core_banking` row, application `EXIT` |
| History chain | `CREATE → SUBMIT → APPROVE → DISBURSE → CORE_BANKING_PUSH → EXIT` |
| Reject flow regression | `EDUCATION` app → `REJECTED`; disbursement returned 400; **0** outbox events created |
| Live app on 8080 | still HTTP 200 throughout |
| Live database | still `5 / 5 / 2 / 2` — no records created or modified |

Verification server stopped, port 8081 released, `target/verify` removed.

---

## 4. Action required from you

The instance currently running on port 8080 was started before these edits and is still executing the **old** compiled classes. Restart it when convenient:

```
.\mvnw.cmd spring-boot:run
```

It will recompile and pick up `.env` automatically. Nothing else is needed — `.env` already contains your existing credentials.

`newgen_loan_test` has been left in place (empty except for the schema, the two product rules and the two verification applications created during this run). It is not used by the application and can be dropped at any time.
