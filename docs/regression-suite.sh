#!/usr/bin/env bash
# Full regression suite against the verification instance (port 8081, test DB).
B=http://localhost:8081
DB="mysql -u root -proot -h 127.0.0.1 newgen_loan_test -N"

pass=0; fail=0
check() { # check <name> <actual> <expected>
  if [ "$2" = "$3" ]; then echo "  PASS  $1 ($2)"; pass=$((pass+1));
  else echo "  FAIL  $1 (got '$2', expected '$3')"; fail=$((fail+1)); fi
}
json() { python -c "import sys,json;d=json.load(sys.stdin);print($1)"; }

echo "== A. Report endpoints =="
for r in applications product-pipeline branch-summary overdue-reviews customers-without-disbursement repeat-applicants; do
  check "GET /api/reports/$r" "$(curl -s -o /dev/null -w '%{http_code}' $B/api/reports/$r)" "200"
done
for r in daily monthly quarterly; do
  check "GET /api/reports/disbursements/$r" "$(curl -s -o /dev/null -w '%{http_code}' "$B/api/reports/disbursements/$r?fromDate=2026-01-01&toDate=2026-12-31")" "200"
done
check "GET /api/reports/disbursements/branch" "$(curl -s -o /dev/null -w '%{http_code}' "$B/api/reports/disbursements/branch?fromDate=2026-01-01&toDate=2026-12-31")" "200"

echo "== B. CSV export =="
check "CSV status" "$(curl -s -o /dev/null -w '%{http_code}' $B/api/reports/overdue-applications/export)" "200"
check "CSV content-type" "$(curl -s -o /dev/null -w '%{content_type}' $B/api/reports/overdue-applications/export)" "text/csv"

echo "== C. PDF export =="
for r in applications product-pipeline repeat-applicants; do
  hdr=$(curl -s "$B/api/reports/export/pdf?report=$r" | head -c 5)
  check "PDF $r signature" "$hdr" "%PDF-"
done
check "PDF unknown report" "$(curl -s -o /dev/null -w '%{http_code}' "$B/api/reports/export/pdf?report=bogus")" "400"

echo "== D. Rejection flow =="
R=$(curl -s -X POST $B/api/applications -H 'Content-Type: application/json' \
  -d '{"name":"Reg Reject","dateOfBirth":"1991-03-03","mobile":"9444444444","product":"PERSONAL","requestedAmount":150000,"tenureMonths":24,"monthlyIncome":50000,"existingMonthlyObligations":0,"action":"SUBMIT"}')
RID=$(echo "$R" | json "d['applicationId']")
check "reject application status" "$(echo "$R" | json "d['status']")" "UNDER_REVIEW"
check "reject decision" "$(curl -s -X POST $B/api/credit-review/$RID -H 'Content-Type: application/json' -d '{"reviewerCode":"OFFICER003","decision":"REJECT","decisionReason":"Policy mismatch"}' | json "d['newStatus']")" "REJECTED"
check "disbursement blocked" "$(curl -s -o /dev/null -w '%{http_code}' -X POST $B/api/disbursements/$RID)" "400"
check "no outbox event" "$($DB -e "SELECT COUNT(*) FROM outbox_event WHERE application_id=$RID;")" "0"
check "history recorded" "$($DB -e "SELECT COUNT(*) FROM application_history WHERE application_id=$RID;")" "3"

echo "== E. Duplicate disbursement =="
A=$(curl -s -X POST $B/api/applications -H 'Content-Type: application/json' \
  -d '{"name":"Reg Dup","dateOfBirth":"1990-04-04","mobile":"9555555555","product":"PERSONAL","requestedAmount":200000,"tenureMonths":30,"monthlyIncome":50000,"existingMonthlyObligations":0,"action":"SUBMIT"}')
AID=$(echo "$A" | json "d['applicationId']")
curl -s -X POST $B/api/credit-review/$AID -H 'Content-Type: application/json' -d '{"reviewerCode":"OFFICER003","decision":"APPROVE","decisionReason":"ok"}' > /dev/null
check "first disbursement" "$(curl -s -X POST $B/api/disbursements/$AID | json "d['status']")" "CORE_BANKING_PUSH"
check "second disbursement blocked" "$(curl -s -o /dev/null -w '%{http_code}' -X POST $B/api/disbursements/$AID)" "400"
check "single disbursement row" "$($DB -e "SELECT COUNT(*) FROM disbursement WHERE application_id=$AID;")" "1"

echo "== F. Overdue threshold =="
mk() { curl -s -X POST $B/api/applications -H 'Content-Type: application/json' \
  -d "{\"name\":\"$1\",\"dateOfBirth\":\"1990-01-01\",\"mobile\":\"$2\",\"product\":\"PERSONAL\",\"requestedAmount\":120000,\"tenureMonths\":24,\"monthlyIncome\":50000,\"existingMonthlyObligations\":0,\"action\":\"SUBMIT\"}" | json "d['applicationId']"; }
D1=$(mk "Overdue One Day" 9666666661); D2=$(mk "Overdue Two Days" 9666666662); D3=$(mk "Overdue Three Days" 9666666663)
$DB -e "UPDATE loan_application SET submitted_at = NOW() - INTERVAL 1 DAY WHERE application_id=$D1;
        UPDATE loan_application SET submitted_at = NOW() - INTERVAL 2 DAY WHERE application_id=$D2;
        UPDATE loan_application SET submitted_at = NOW() - INTERVAL 3 DAY WHERE application_id=$D3;" > /dev/null
RUN1=$(curl -s -X POST $B/api/utilities/overdue-review/run)
check "run1 processed (only >2 days)" "$(echo "$RUN1" | json "d['applicationsProcessed']")" "1"
check "run1 alerts created" "$(echo "$RUN1" | json "d['alertsCreated']")" "1"
check "alert is REVIEW_OVERDUE" "$($DB -e "SELECT alert_type FROM system_alerts WHERE application_id=$D3;")" "REVIEW_OVERDUE"
check "no alert at exactly 2 days" "$($DB -e "SELECT COUNT(*) FROM system_alerts WHERE application_id=$D2;")" "0"
check "no alert below 2 days" "$($DB -e "SELECT COUNT(*) FROM system_alerts WHERE application_id=$D1;")" "0"
RUN2=$(curl -s -X POST $B/api/utilities/overdue-review/run)
check "run2 duplicate alerts prevented" "$(echo "$RUN2" | json "d['alertsCreated']")" "0"

echo "== G. Utility run visibility =="
check "utility runs listed" "$(curl -s "$B/api/utilities/runs?limit=2" | json "d['totalRuns']")" "2"
check "limit clamped" "$(curl -s "$B/api/utilities/runs?limit=9999" | json "d['totalRuns'] <= 20")" "True"

echo "== H. History and details =="
check "history entries for dup app" "$(curl -s $B/api/applications/$AID/history | json "d['totalEntries']")" "6"
check "history 404 for missing" "$(curl -s -o /dev/null -w '%{http_code}' $B/api/applications/999999/history)" "404"
check "details by number" "$(curl -s -o /dev/null -w '%{http_code}' $B/api/credit-review/by-number/$(echo "$A" | json "d['applicationNumber']")/details)" "200"
check "customer by mobile" "$(curl -s $B/api/customers/by-mobile/9555555555 | json "d['found']")" "True"
check "customer 404" "$(curl -s -o /dev/null -w '%{http_code}' $B/api/customers/999999)" "404"

echo "== I. Dashboard consistency =="
SUM=$(curl -s $B/api/dashboard/summary)
check "dashboard total matches DB" "$(echo "$SUM" | json "d['totalApplications']")" "$($DB -e 'SELECT COUNT(*) FROM loan_application;')"
check "disbursed count matches DB" "$(echo "$SUM" | json "d['disbursed']")" "$($DB -e 'SELECT COUNT(*) FROM disbursement;')"
check "under review matches DB" "$(echo "$SUM" | json "d['underReview']")" "$($DB -e "SELECT COUNT(*) FROM loan_application WHERE status='UNDER_REVIEW';")"

echo "== J. Core banking completion (wait for scheduler) =="
sleep 13
check "dup app reached EXIT" "$($DB -e "SELECT status FROM loan_application WHERE application_id=$AID;")" "EXIT"
check "single core record" "$($DB -e "SELECT COUNT(*) FROM ng_core_banking WHERE application_id=$AID;")" "1"
check "event SUCCESS" "$($DB -e "SELECT status FROM outbox_event WHERE application_id=$AID;")" "SUCCESS"
check "final history step" "$($DB -e "SELECT new_status FROM application_history WHERE application_id=$AID ORDER BY history_id DESC LIMIT 1;")" "EXIT"

echo
echo "RESULT: $pass passed, $fail failed"
exit $((fail > 0))
