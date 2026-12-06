
-- REPORT 1: APPLICATION REGISTER
-- Filter by product and status.

SELECT
    la.application_number,
    c.name AS customer_name,
    la.product,
    la.requested_amount,
    la.proposed_emi,
    la.status,
    la.submitted_at
FROM loan_application la
JOIN customer c
    ON la.customer_id = c.customer_id
WHERE (? IS NULL OR la.product = ?)
  AND (? IS NULL OR la.status = ?)
ORDER BY la.created_at DESC;


-- REPORT 2: PRODUCT PIPELINE
-- Application count and amount by product and status.

SELECT
    product,
    status,
    COUNT(*) AS application_count,
    SUM(requested_amount) AS total_requested_amount
FROM loan_application
GROUP BY product, status
ORDER BY product, status;


-- REPORT 3: BRANCH AND PRODUCT SUMMARY
-- Application count and amount by branch and product.

SELECT
    branch_code,
    branch_name,
    product,
    COUNT(*) AS application_count,
    SUM(requested_amount) AS total_requested_amount
FROM loan_application
GROUP BY branch_code, branch_name, product
ORDER BY branch_name, product;


-- REPORT 4A: DAILY DISBURSEMENT
-- Date range is supplied by the user.

SELECT
    DATE(d.disbursed_at) AS disbursement_date,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY DATE(d.disbursed_at)
ORDER BY disbursement_date;


-- REPORT 4B: MONTHLY DISBURSEMENT

SELECT
    YEAR(d.disbursed_at) AS year,
    MONTH(d.disbursed_at) AS month,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY YEAR(d.disbursed_at), MONTH(d.disbursed_at)
ORDER BY year, month;


-- REPORT 4C: QUARTERLY DISBURSEMENT

SELECT
    YEAR(d.disbursed_at) AS year,
    QUARTER(d.disbursed_at) AS quarter,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY YEAR(d.disbursed_at), QUARTER(d.disbursed_at)
ORDER BY year, quarter;


-- REPORT 4D: BRANCH-WISE DISBURSEMENT

SELECT
    la.branch_code,
    la.branch_name,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
JOIN loan_application la
    ON d.application_id = la.application_id
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY la.branch_code, la.branch_name
ORDER BY la.branch_name;


-- REPORT 5: OVERDUE REVIEWS

SELECT
    la.application_id,
    la.application_number,
    c.name AS customer_name,
    la.requested_amount,
    la.submitted_at,
    DATEDIFF(CURRENT_DATE, DATE(la.submitted_at))
        AS days_waiting
FROM loan_application la
JOIN customer c
    ON la.customer_id = c.customer_id
WHERE la.status = 'UNDER_REVIEW'
  AND la.submitted_at IS NOT NULL
  AND DATEDIFF(CURRENT_DATE, DATE(la.submitted_at)) > 2
ORDER BY la.submitted_at;


-- REPORT 6A: CUSTOMERS WITHOUT DISBURSEMENT
-- Return each customer once.

SELECT
    c.customer_id,
    c.name AS customer_name,
    COUNT(la.application_id) AS application_count
FROM customer c
JOIN loan_application la
    ON c.customer_id = la.customer_id
LEFT JOIN disbursement d
    ON la.application_id = d.application_id
GROUP BY c.customer_id, c.name
HAVING COUNT(d.disbursement_id) = 0;


-- REPORT 6B: REPEAT APPLICANTS
-- Customers with more than one application.

SELECT
    c.customer_id,
    c.name AS customer_name,
    COUNT(la.application_id) AS application_count,
    SUM(la.requested_amount) AS total_requested_amount
FROM customer c
JOIN loan_application la
    ON c.customer_id = la.customer_id
GROUP BY c.customer_id, c.name
HAVING COUNT(la.application_id) > 1;
