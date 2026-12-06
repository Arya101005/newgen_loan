# Known Limitations and Open Questions

Everything here is a deliberate, documented boundary — not a hidden defect.
Items marked **open question** could not be resolved because the official assignment
wording was not available in the workspace.

---

## 1. No authentication or authorisation

Every endpoint is open. `reviewerCode` is supplied by the client and the UI hard-codes
`OFFICER001`, so reviewer identity is not authenticated. Anyone who can reach the port can
approve, disburse or trigger the overdue utility.

*Why left as is:* the original application had no security layer and adding one would change
every request contract. **Open question:** required by the assignment?

---

## 2. Branch dimension is not selectable — **open question**

`loan_application.branch_code` and `branch_name` exist with defaults (`CHN001`,
`Chennai Main Branch`), but no code path ever sets them. Consequently:

- **Branch Summary** and **Branch-wise Disbursement** can only ever report one branch.
- All five existing applications carry `CHN001`.

To make branch reporting meaningful the application form, `LoanApplicationRequest` and the
insert would each need a branch field. That is an additive, backward-compatible change, but
it was **not implemented** because the requirement could not be verified and it changes the
application creation contract. Say the word and it can be added.

---

## 3. Dates cross the API as UTC-shifted timestamps

`date_of_birth` and other `DATE` values are serialised as e.g. `2005-12-05T18:30:00.000Z`
for a stored `2005-12-06`. This is correct in IST (the JVM timezone) and displays correctly
in the UI, but a client in another timezone may render the previous day.

*Impact:* presentation only; stored data is correct.

---

## 4. Outbox retry exhaustion is silent

An event is retried while `retry_count < 3`. After the third failure the event stays `FAILED`
and is never picked up again, and the application stays in `CORE_BANKING_PUSH`. There is no
alert or dead-letter view for that condition.

*This is required behaviour in one sense* — a failed push must not move the loan to `EXIT` —
but there is no operator notification. `GET /api/core-banking/events` shows such rows
(filter "Processing Error Details").

---

## 5. Customer name length is not validated

`CustomerRequest.name` has `@NotBlank` but no `@Size(max = 100)`, while the column is
`varchar(100)` and `LoanApplicationRequest.name` does enforce the limit. A name longer than
100 characters submitted to `POST /api/customers` would raise a data-truncation error and
return **500** rather than 400.

*Proposed one-line fix (not applied):* add `@Size(max = 100, message = "…")` to
`CustomerRequest.name`.

---

## 6. Customer de-duplication is check-then-insert

`LoanService` looks up the mobile, then inserts. Two simultaneous submissions with the same
new mobile can both pass the check; the unique index then rejects the second insert with an
unhandled `DuplicateKeyException`, producing **500** instead of a friendly 400.

*Impact:* narrow race, no data corruption (the unique index wins).

---

## 7. DevTools exposes stack traces (development only)

Because `spring-boot-devtools` is on the runtime classpath during `spring-boot:run`, Spring
returns `"trace": "org.springframework…"` inside error bodies. The packaged jar excludes
DevTools, so this does not affect a deployed build. Set
`server.error.include-stacktrace=never` if the dev console output must be suppressed.

---

## 8. CSV export does not neutralise spreadsheet formulas

The overdue CSV quotes and escapes all text fields, but a value beginning with `=`, `+`, `-`
or `@` is not prefixed. Relevant only if an exported file is opened in a spreadsheet with
attacker-controlled names. Low risk for an internal tool.

---

## 9. No pagination

`/api/dashboard/applications`, `/api/customers` and the reports return every row. Fine for
the current dataset; would need paging at scale.

---

## 10. Reporting semantics to confirm — **open question**

- Dashboard `approved` is cumulative and includes `DISBURSED`, `CORE_BANKING_PUSH` and `EXIT`.
- Dashboard `disbursed` counts disbursement transactions, not applications.
- The overdue CSV named `pending_reviews.csv` contains **all** pending reviews, each flagged
  `OverdueFlag` Yes/No, rather than only the overdue ones.
- `POST /api/customers` allows a customer with no loan; `age` is checked at customer creation
  and again only when a new customer is created from the application form.

Each is defensible but none is confirmed against the assignment wording.

---

## 11. Test coverage boundaries

- No JUnit integration tests; integration evidence is the executable regression suite.
- Concurrency and failure injection were not exercised (see `TEST-REPORT.md` §6).
- Screenshots could not be captured because the Freebuff window was not visible; UI states
  were verified through the accessibility tree instead.

---

## 12. Deliberate design choices worth knowing

- **`CORE_BANKING_PUSH` is a resting state.** The application waits there while the outbox
  event is pending. If the scheduler is stopped, loans remain in that state until it resumes —
  which is the intended meaning of the state.
- **Disbursement always releases the full approved amount**; no partial disbursement, and the
  payment reference is generated rather than supplied.
- **Browser printing is still available** alongside the new server-side PDF export.
