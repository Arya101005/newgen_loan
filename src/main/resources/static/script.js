
let allApplications = [];
let allCustomers = [];
let allReviewApplications = [];
let currentReportData = [];
let currentReportTitle = "";
let currentReportType = "";
let currentReportFilters = "";
let selectedReviewApplication = null;
let existingApplicationCustomer = null;

const REVIEWER_CODE = "OFFICER001";

// ---------------- REPORT CONFIGURATION ----------------

const reportConfigurations = {
    applications: {
        title: "Application Register",
        description: "Applications filtered by product and status.",
        endpoint: "/api/reports/applications"
    },
    "product-pipeline": {
        title: "Product Pipeline",
        description: "Application count grouped by product and status.",
        endpoint: "/api/reports/product-pipeline"
    },
    "branch-summary": {
        title: "Branch Summary",
        description: "Application totals grouped by branch and product.",
        endpoint: "/api/reports/branch-summary"
    },
    "daily-disbursements": {
        title: "Daily Disbursements",
        description: "Daily disbursement summary.",
        endpoint: "/api/reports/disbursements/daily"
    },
    "monthly-disbursements": {
        title: "Monthly Disbursements",
        description: "Monthly disbursement summary.",
        endpoint: "/api/reports/disbursements/monthly"
    },
    "quarterly-disbursements": {
        title: "Quarterly Disbursements",
        description: "Quarterly disbursement summary.",
        endpoint: "/api/reports/disbursements/quarterly"
    },
    "branch-disbursements": {
        title: "Branch-wise Disbursements",
        description: "Disbursement summary by branch.",
        endpoint: "/api/reports/disbursements/branch"
    },
    "overdue-reviews": {
        title: "Overdue Reviews",
        description: "Applications pending review for more than two days.",
        endpoint: "/api/reports/overdue-reviews"
    },
    "customers-without-disbursement": {
        title: "Customers Without Disbursement",
        description: "Customers without a recorded loan disbursement.",
        endpoint: "/api/reports/customers-without-disbursement"
    },
    "repeat-applicants": {
        title: "Repeat Applicants",
        description: "Customers with multiple applications.",
        endpoint: "/api/reports/repeat-applicants"
    }
};

// ---------------- COMMON HELPERS ----------------

function formatCurrency(value) {
    if (value === null || value === undefined || value === "") {
        return "Not available";
    }

    return "₹" + Number(value).toLocaleString("en-IN", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
}

function getValue(object, ...keys) {
    for (const key of keys) {
        if (object && object[key] !== undefined && object[key] !== null) {
            return object[key];
        }
    }

    return null;
}

function formatDate(value) {
    if (!value) return "-";

    const date = new Date(value);

    return Number.isNaN(date.getTime())
        ? String(value)
        : date.toLocaleDateString("en-IN");
}

function showElement(id) {
    document.getElementById(id)?.classList.remove("hidden");
}

function hideElement(id) {
    document.getElementById(id)?.classList.add("hidden");
}

async function readResponse(response) {
    const text = await response.text();

    if (!text) return {};

    try {
        return JSON.parse(text);
    } catch {
        return { message: text };
    }
}

function getErrorMessage(result, fallback) {
    if (result.error) return result.error;
    if (result.message) return result.message;

    if (result.errors && typeof result.errors === "object") {
        return Object.values(result.errors).join(", ");
    }

    return fallback;
}

function createStatusBadge(status) {
    const badge = document.createElement("span");

    const classes = {
        DRAFT: "draft",
        UNDER_REVIEW: "review",
        APPROVED: "approved",
        REJECTED: "rejected",
        DISBURSED: "disbursed",
        CORE_BANKING_PUSH: "core_banking_push",
        EXIT: "exit"
    };

    badge.className = "status " + (classes[status] || "draft");
    badge.textContent = String(status || "UNKNOWN").replaceAll("_", " ");

    return badge;
}

// ---------------- NEW APPLICATION ----------------

// The application form is created dynamically.
// It is displayed only inside the Applications section.

function setupNewApplicationButton() {
    // Remove the old global placeholder button from the dashboard header.
    const oldButton = document.querySelector(
        '.top-actions button[onclick="showMessage()"]'
    );

    if (oldButton) {
        oldButton.remove();
    }

    const heading = document.querySelector(
        "#applicationsPage .application-management .panel-heading"
    );

    if (!heading) return;

    let button = document.getElementById("newApplicationBtn");

    if (!button) {
        button = document.createElement("button");
        button.id = "newApplicationBtn";
        button.type = "button";
        button.className = "primary-btn";
        button.textContent = "+ New Application";

        button.addEventListener("click", showApplicationForm);

        const actions = document.createElement("div");
        actions.className = "panel-actions";

        const refreshButton = heading.querySelector("button");

        if (refreshButton) {
            actions.appendChild(refreshButton);
        }

        actions.appendChild(button);
        heading.appendChild(actions);
    }

    createApplicationForm();
}

function createApplicationForm() {
    const managementPanel = document.querySelector(
        "#applicationsPage .application-management"
    );

    if (!managementPanel ||
        document.getElementById("applicationFormPanel")) {
        return;
    }

    const panel = document.createElement("div");

    panel.id = "applicationFormPanel";
    panel.className = "panel customer-form-panel hidden";

    panel.innerHTML = `
        <div class="panel-heading">
            <div>
                <h3>New Loan Application</h3>
                <p>Enter customer and loan details to submit an application</p>
            </div>
            <button type="button"
                    class="secondary-btn"
                    id="cancelApplicationBtn">
                Cancel
            </button>
        </div>

        <form id="newApplicationForm">

            <h4>Customer Information</h4>

            <div class="report-filter-grid">
                <div class="report-field">
                    <label for="applicationCustomerName">Customer Name</label>
                    <input
                        type="text"
                        id="applicationCustomerName"
                        maxlength="100"
                        placeholder="Enter full name"
                        required
                    >
                </div>

                <div class="report-field">
                    <label for="applicationDob">Date of Birth</label>
                    <input
                        type="date"
                        id="applicationDob"
                        required
                    >
                </div>

                <div class="report-field">
                    <label for="applicationMobile">Mobile Number</label>
                    <input
                        type="tel"
                        id="applicationMobile"
                        maxlength="10"
                        pattern="[0-9]{10}"
                        placeholder="10-digit mobile number"
                        required
                    >
                </div>
            </div>

            <h4>Loan Information</h4>

            <div class="report-filter-grid">
                <div class="report-field">
                    <label for="applicationProduct">Loan Product</label>
                    <select id="applicationProduct" required>
                        <option value="">Select Product</option>
                        <option value="PERSONAL">Personal Loan</option>
                        <option value="EDUCATION">Education Loan</option>
                    </select>
                </div>

                <div class="report-field">
                    <label for="applicationAmount">Requested Amount (₹)</label>
                    <input
                        type="number"
                        id="applicationAmount"
                        min="1"
                        step="0.01"
                        placeholder="Enter loan amount"
                        required
                    >
                </div>

                <div class="report-field">
                    <label for="applicationTenure">Tenure (Months)</label>
                    <input
                        type="number"
                        id="applicationTenure"
                        min="1"
                        step="1"
                        placeholder="Enter tenure"
                        required
                    >
                </div>

                <div class="report-field">
                    <label for="applicationIncome">Monthly Income (₹)</label>
                    <input
                        type="number"
                        id="applicationIncome"
                        min="1"
                        step="0.01"
                        placeholder="Enter monthly income"
                        required
                    >
                </div>

                <div class="report-field">
                    <label for="applicationObligations">
                        Existing Monthly Obligations (₹)
                    </label>
                    <input
                        type="number"
                        id="applicationObligations"
                        min="0"
                        step="0.01"
                        value="0"
                        required
                    >
                </div>
            </div>

            <div class="report-actions">
                <button
                    type="submit"
                    class="primary-btn"
                    id="applicationSubmitBtn"
                >
                    Submit Application
                </button>

                <button
                    type="button"
                    class="secondary-btn"
                    id="cancelApplicationBtnBottom"
                >
                    Cancel
                </button>
            </div>

            <p id="applicationFormMessage" class="report-message"></p>
        </form>
    `;

    const filters = managementPanel.querySelector(".filters");

    if (filters) {
        managementPanel.insertBefore(panel, filters);
    } else {
        managementPanel.appendChild(panel);
    }

    document.getElementById("newApplicationForm")
        .addEventListener("submit", saveApplication);

    document.getElementById("cancelApplicationBtn")
        .addEventListener("click", hideApplicationForm);

    document.getElementById("cancelApplicationBtnBottom")
        .addEventListener("click", hideApplicationForm);

    // If the mobile number changes, discard the previous lookup result.
    document.getElementById("applicationMobile")
        .addEventListener("input", resetApplicationCustomerLookup);

    // Do not allow future dates for customer DOB.
    document.getElementById("applicationDob").max =
        new Date().toISOString().split("T")[0];
}

function showApplicationForm() {
    createApplicationForm();

    const panel = document.getElementById("applicationFormPanel");

    if (!panel) return;

    panel.classList.remove("hidden");

    document.getElementById("applicationFormMessage").textContent = "";
    document.getElementById("applicationCustomerName").focus();

    panel.scrollIntoView({
        behavior: "smooth",
        block: "start"
    });
}

function hideApplicationForm() {
    const form = document.getElementById("newApplicationForm");
    const panel = document.getElementById("applicationFormPanel");
    const message = document.getElementById("applicationFormMessage");

    form?.reset();
    resetApplicationCustomerLookup();
    panel?.classList.add("hidden");

    if (message) {
        message.textContent = "";
        message.className = "report-message";
    }
}

function resetApplicationCustomerLookup() {
    existingApplicationCustomer = null;

    const nameInput = document.getElementById("applicationCustomerName");
    const dobInput = document.getElementById("applicationDob");

    if (nameInput) {
        nameInput.readOnly = false;
    }

    if (dobInput) {
        dobInput.disabled = false;
        dobInput.required = true;
    }
}

async function lookupApplicationCustomer() {
    const mobileInput = document.getElementById("applicationMobile");
    const nameInput = document.getElementById("applicationCustomerName");
    const dobInput = document.getElementById("applicationDob");
    const message = document.getElementById("applicationFormMessage");

    const mobile = mobileInput.value.trim();

    if (!/^[0-9]{10}$/.test(mobile)) {
        existingApplicationCustomer = null;
        message.textContent = "Enter a valid 10-digit mobile number.";
        message.className = "report-message error";
        return false;
    }

    try {
        const response = await fetch(
            `/api/customers?search=${encodeURIComponent(mobile)}`
        );

        const result = await readResponse(response);

        if (!response.ok) {
            throw new Error(
                getErrorMessage(result, "Unable to look up customer.")
            );
        }

        const customers = Array.isArray(result)
            ? result
            : (Array.isArray(result.customers) ? result.customers : []);

        const matchedCustomer = customers.find(customer =>
            String(getValue(
                customer,
                "mobile",
                "mobileNumber",
                "mobile_number"
            ) || "").trim() === mobile
        );

        if (matchedCustomer) {
            existingApplicationCustomer = matchedCustomer;

            const customerName = getValue(
                matchedCustomer,
                "name",
                "customerName",
                "customer_name"
            );

            const customerDob = getValue(
                matchedCustomer,
                "dateOfBirth",
                "date_of_birth",
                "dob"
            );

            if (customerName) {
                nameInput.value = customerName;
            }

            nameInput.readOnly = true;
            dobInput.required = false;

            if (customerDob) {
                dobInput.value = String(customerDob).substring(0, 10);
            }

            dobInput.disabled = true;

            message.textContent =
                "Existing customer found. Their customer record will be reused for this loan application.";
            message.className = "report-message success";

        } else {
            existingApplicationCustomer = null;
            nameInput.readOnly = false;
            dobInput.disabled = false;
            dobInput.required = true;

            message.textContent =
                "No customer found. Enter the customer's name and date of birth to register a new customer.";
            message.className = "report-message";
        }

        return true;

    } catch (error) {
        console.error("Customer lookup error:", error);

        existingApplicationCustomer = null;
        nameInput.readOnly = false;
        dobInput.disabled = false;
        dobInput.required = true;

        message.textContent = error.message ||
            "Unable to look up customer. Please try again.";
        message.className = "report-message error";

        return false;
    }
}

async function saveApplication(event) {
    event.preventDefault();

    const form = document.getElementById("newApplicationForm");
    const submitButton = document.getElementById("applicationSubmitBtn");
    const message = document.getElementById("applicationFormMessage");

    const mobile = document.getElementById("applicationMobile").value.trim();

    if (!/^[0-9]{10}$/.test(mobile)) {
        message.textContent = "Enter a valid 10-digit mobile number.";
        message.className = "report-message error";
        return;
    }

    // Always check the customer record immediately before submitting.
    const lookupSucceeded = await lookupApplicationCustomer();
    if (!lookupSucceeded) return;

    // Validate after lookup because an existing customer's DOB is populated
    // from the customer record and the DOB field is disabled.
    if (!form.reportValidity()) return;

    const application = {
        name: document.getElementById("applicationCustomerName").value.trim(),
        dateOfBirth: document.getElementById("applicationDob").value,
        mobile: mobile,
        product: document.getElementById("applicationProduct").value,
        requestedAmount: Number(
            document.getElementById("applicationAmount").value
        ),
        tenureMonths: Number(
            document.getElementById("applicationTenure").value
        ),
        monthlyIncome: Number(
            document.getElementById("applicationIncome").value
        ),
        existingMonthlyObligations: Number(
            document.getElementById("applicationObligations").value
        ),
        action: "SUBMIT"
    };

    if (application.requestedAmount <= 0 ||
        application.tenureMonths <= 0 ||
        application.monthlyIncome <= 0 ||
        application.existingMonthlyObligations < 0) {
        message.textContent = "Please enter valid loan and income details.";
        message.className = "report-message error";
        return;
    }

    submitButton.disabled = true;
    message.textContent = "Submitting loan application...";
    message.className = "report-message";

    try {
        const response = await fetch("/api/applications", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(application)
        });

        const result = await readResponse(response);

        if (!response.ok) {
            throw new Error(
                getErrorMessage(result, "Unable to submit application.")
            );
        }

        const applicationNumber = getValue(
            result,
            "applicationNumber",
            "application_number"
        );

        message.textContent = applicationNumber
            ? `Application submitted successfully. Application Number: ${applicationNumber}`
            : (result.message || "Application submitted successfully.");

        message.className = "report-message success";

        form.reset();

        await loadApplications();
        await loadDashboard();

        // Keep the success message visible briefly before hiding the form.
        setTimeout(() => {
            hideApplicationForm();
        }, 2500);

    } catch (error) {
        console.error("Application submission error:", error);

        message.textContent = error.message;
        message.className = "report-message error";

    } finally {
        submitButton.disabled = false;
    }
}

// ---------------- DASHBOARD ----------------

async function loadDashboard() {
    try {
        const response = await fetch("/api/dashboard/summary");

        if (!response.ok) {
            throw new Error("Unable to load dashboard");
        }

        const data = await response.json();

        document.getElementById("totalApplications").textContent =
            data.totalApplications ?? 0;

        document.getElementById("underReview").textContent =
            data.underReview ?? 0;

        document.getElementById("approved").textContent =
            data.approved ?? 0;

        document.getElementById("disbursed").textContent =
            data.disbursed ?? 0;

        displayRecentApplications(data.recentApplications || []);

    } catch (error) {
        console.error("Dashboard error:", error);
    }
}

function displayRecentApplications(applications) {
    const table = document.getElementById("applicationTable");
    if (!table) return;

    table.innerHTML = "";

    if (!applications.length) {
        table.innerHTML =
            '<tr><td colspan="5">No recent applications found.</td></tr>';
        return;
    }

    applications.forEach(application => {
        const row = document.createElement("tr");

        [
            application.applicationNumber,
            application.customerName,
            application.product,
            formatCurrency(application.amount)
        ].forEach(value => {
            const cell = document.createElement("td");
            cell.textContent = value ?? "-";
            row.appendChild(cell);
        });

        const statusCell = document.createElement("td");
        statusCell.appendChild(createStatusBadge(application.status));
        row.appendChild(statusCell);

        table.appendChild(row);
    });
}

// ---------------- APPLICATION REGISTER ----------------

async function loadApplications() {
    const table = document.getElementById("allApplicationsTable");
    if (!table) return;

    table.innerHTML =
        '<tr><td colspan="7">Loading applications...</td></tr>';

    try {
        const response = await fetch("/api/dashboard/applications");

        if (!response.ok) {
            throw new Error("Unable to fetch applications");
        }

        const data = await response.json();

        allApplications = data.applications || [];

        const count = document.getElementById("applicationCount");

        if (count) {
            count.textContent = allApplications.length;
        }

        filterApplications();

    } catch (error) {
        console.error("Applications error:", error);

        table.innerHTML =
            '<tr><td colspan="7">Unable to load applications.</td></tr>';
    }
}

function filterApplications() {
    const searchInput = document.getElementById("searchInput");
    const statusInput = document.getElementById("statusFilter");
    const productInput = document.getElementById("productFilter");

    if (!searchInput || !statusInput || !productInput) return;

    const searchValue = searchInput.value.toLowerCase().trim();
    const selectedStatus = statusInput.value;
    const selectedProduct = productInput.value;

    const filtered = allApplications.filter(application => {
        const matchesSearch =
            String(application.applicationNumber || "")
                .toLowerCase().includes(searchValue) ||
            String(application.customerName || "")
                .toLowerCase().includes(searchValue);

        return matchesSearch &&
            (selectedStatus === "ALL" ||
                application.status === selectedStatus) &&
            (selectedProduct === "ALL" ||
                application.product === selectedProduct);
    });

    displayAllApplications(filtered);

    const count = document.getElementById("filteredCount");

    if (count) {
        count.textContent = filtered.length;
    }
}

function displayAllApplications(applications) {
    const table = document.getElementById("allApplicationsTable");
    const emptyMessage = document.getElementById("emptyMessage");

    if (!table) return;

    table.innerHTML = "";

    if (!applications.length) {
        emptyMessage?.classList.remove("hidden");

        table.innerHTML =
            '<tr><td colspan="7">No applications match your search.</td></tr>';

        return;
    }

    emptyMessage?.classList.add("hidden");

    applications.forEach(application => {
        const row = document.createElement("tr");

        [
            application.applicationNumber,
            application.customerName,
            application.product,
            formatCurrency(application.amount),
            (application.tenure ?? "-") + " Months"
        ].forEach(value => {
            const cell = document.createElement("td");
            cell.textContent = value ?? "-";
            row.appendChild(cell);
        });

        const historyCell = document.createElement("td");

        const historyButton = document.createElement("button");
        historyButton.type = "button";
        historyButton.className = "secondary-btn history-btn";
        historyButton.textContent = "History";
        historyButton.addEventListener("click", () =>
            openApplicationHistory(
                application.applicationNumber,
                application.customerName
            )
        );

        historyCell.appendChild(historyButton);
        row.appendChild(historyCell);

        table.appendChild(row);
    });
}

// ---------------- APPLICATION HISTORY ----------------

async function openApplicationHistory(applicationNumber, customerName) {
    const modal = document.getElementById("historyModal");
    const subtitle = document.getElementById("historySubtitle");
    const body = document.getElementById("historyTableBody");
    const message = document.getElementById("historyMessage");

    if (!modal || !body) return;

    modal.classList.remove("hidden");

    subtitle.textContent =
        applicationNumber + (customerName ? " · " + customerName : "");

    message.textContent = "";
    body.innerHTML = '<tr><td colspan="7">Loading history...</td></tr>';

    try {
        // The applications list exposes the application number, so resolve
        // the numeric id through the existing details endpoint.
        const detailsResponse = await fetch(
            `/api/credit-review/by-number/${encodeURIComponent(applicationNumber)}/details`
        );

        if (!detailsResponse.ok) {
            throw new Error("Unable to resolve this application.");
        }

        const details = await detailsResponse.json();

        const historyResponse = await fetch(
            `/api/applications/${details.applicationId}/history`
        );

        if (!historyResponse.ok) {
            throw new Error("Unable to load history for this application.");
        }

        const data = await historyResponse.json();
        const entries = Array.isArray(data.history) ? data.history : [];

        body.innerHTML = "";

        if (!entries.length) {
            body.innerHTML =
                '<tr><td colspan="7">No history recorded for this application.</td></tr>';

            message.textContent = "This application has no audit trail yet.";
            return;
        }

        entries.forEach((entry, index) => {
            const row = document.createElement("tr");

            const values = [
                index + 1,
                entry.action || "-",
                entry.previousStatus || "—",
                entry.newStatus || "-",
                entry.performedBy || "-",
                entry.performedAt
                    ? new Date(entry.performedAt).toLocaleString("en-IN")
                    : "-",
                entry.remarks || "-"
            ];

            values.forEach(value => {
                const cell = document.createElement("td");
                cell.textContent = value;
                row.appendChild(cell);
            });

            body.appendChild(row);
        });

        message.textContent = entries.length +
            (entries.length === 1 ? " entry" : " entries");

    } catch (error) {
        console.error("History error:", error);

        body.innerHTML =
            '<tr><td colspan="7">Unable to load history.</td></tr>';

        message.textContent = error.message;
    }
}

function closeHistoryModal() {
    document.getElementById("historyModal")?.classList.add("hidden");
}

// ---------------- CUSTOMER MANAGEMENT ----------------

async function loadCustomers() {
    const table = document.getElementById("customerTableBody");

    if (table) {
        table.innerHTML =
            '<tr><td colspan="4">Loading customers...</td></tr>';
    }

    try {
        const response = await fetch("/api/customers");

        if (!response.ok) {
            throw new Error("Unable to load customers");
        }

        const data = await response.json();

        allCustomers = data.customers || [];

        const totalElement = document.getElementById("totalCustomers");

        if (totalElement) {
            totalElement.textContent =
                data.totalCustomers ?? allCustomers.length;
        }

        filterCustomers();

    } catch (error) {
        console.error("Customer loading error:", error);

        if (table) {
            table.innerHTML =
                '<tr><td colspan="4">Unable to load customers.</td></tr>';
        }
    }
}

function filterCustomers() {
    const searchInput = document.getElementById("customerSearchInput");

    const searchValue = searchInput
        ? searchInput.value.toLowerCase().trim()
        : "";

    const filtered = allCustomers.filter(customer => {
        const id = String(
            getValue(customer, "customer_id", "customerId") || ""
        );

        const name = String(
            getValue(customer, "name", "customer_name", "customerName") || ""
        );

        const mobile = String(getValue(customer, "mobile") || "");

        return id.includes(searchValue) ||
            name.toLowerCase().includes(searchValue) ||
            mobile.includes(searchValue);
    });

    displayCustomers(filtered);
}

function displayCustomers(customers) {
    const table = document.getElementById("customerTableBody");
    const emptyMessage = document.getElementById("customerEmptyMessage");

    if (!table) return;

    table.innerHTML = "";

    if (!customers.length) {
        emptyMessage?.classList.remove("hidden");

        table.innerHTML =
            '<tr><td colspan="4">No customers found.</td></tr>';

        return;
    }

    emptyMessage?.classList.add("hidden");

    customers.forEach(customer => {
        const row = document.createElement("tr");

        [
            getValue(customer, "customer_id", "customerId"),
            getValue(customer, "name", "customer_name", "customerName"),
            formatDate(getValue(customer, "date_of_birth", "dateOfBirth")),
            getValue(customer, "mobile")
        ].forEach(value => {
            const cell = document.createElement("td");
            cell.textContent = value ?? "-";
            row.appendChild(cell);
        });

        table.appendChild(row);
    });
}

function showCustomerForm() {
    showElement("customerFormPanel");
    document.getElementById("customerName")?.focus();
}

function hideCustomerForm() {
    hideElement("customerFormPanel");

    document.getElementById("customerForm")?.reset();

    const message = document.getElementById("customerFormMessage");

    if (message) {
        message.textContent = "";
        message.className = "form-message";
    }
}

async function saveCustomer(event) {
    event.preventDefault();

    const message = document.getElementById("customerFormMessage");
    const submitButton = document.getElementById("customerSubmitBtn");

    const customer = {
        name: document.getElementById("customerName").value.trim(),
        dateOfBirth: document.getElementById("customerDob").value,
        mobile: document.getElementById("customerMobile").value.trim()
    };

    if (!message || !submitButton) return;

    message.textContent = "Saving customer...";
    message.className = "form-message";

    submitButton.disabled = true;

    try {
        const response = await fetch("/api/customers", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(customer)
        });

        const result = await readResponse(response);

        if (!response.ok) {
            throw new Error(
                getErrorMessage(result, "Unable to save customer")
            );
        }

        message.textContent = "Customer added successfully.";
        message.className = "form-message success";

        await loadCustomers();

        document.getElementById("customerForm").reset();

        setTimeout(hideCustomerForm, 1000);

    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";

    } finally {
        submitButton.disabled = false;
    }
}

// ---------------- CREDIT REVIEW ----------------

async function loadReviewApplications() {
    const table = document.getElementById("reviewTableBody");
    if (!table) return;

    table.innerHTML =
        '<tr><td colspan="7">Loading pending applications...</td></tr>';

    clearReviewDetails();

    try {
        const response = await fetch("/api/dashboard/applications");

        if (!response.ok) {
            throw new Error("Unable to load applications");
        }

        const data = await response.json();

        const pendingApplications = (data.applications || [])
            .filter(application => application.status === "UNDER_REVIEW");

        allReviewApplications = await Promise.all(
            pendingApplications.map(async application => {
                const applicationNumber = application.applicationNumber;

                try {
                    const detailsResponse = await fetch(
                        `/api/credit-review/by-number/${encodeURIComponent(applicationNumber)}/details`
                    );

                    if (!detailsResponse.ok) {
                        throw new Error("Assessment could not be loaded");
                    }

                    const details = await detailsResponse.json();

                    return {
                        ...application,
                        ...details
                    };

                } catch (error) {
                    console.error(
                        "Assessment error:",
                        applicationNumber,
                        error
                    );

                    return {
                        ...application,
                        assessmentError: error.message
                    };
                }
            })
        );

        const count = document.getElementById("pendingReviewCount");

        if (count) {
            count.textContent = allReviewApplications.length;
        }

        filterReviewApplications();

    } catch (error) {
        console.error("Credit review loading error:", error);

        table.innerHTML =
            '<tr><td colspan="7">Unable to load review applications.</td></tr>';

        showReviewMessage(error.message, true);
    }
}

function filterReviewApplications() {
    const searchInput = document.getElementById("reviewSearchInput");

    const searchValue = searchInput
        ? searchInput.value.toLowerCase().trim()
        : "";

    const filtered = allReviewApplications.filter(application => {
        return String(application.applicationNumber || "")
            .toLowerCase().includes(searchValue) ||
            String(application.customerName || "")
                .toLowerCase().includes(searchValue);
    });

    displayReviewApplications(filtered);
}

function displayReviewApplications(applications) {
    const table = document.getElementById("reviewTableBody");
    if (!table) return;

    table.innerHTML = "";

    if (!applications.length) {
        table.innerHTML =
            '<tr><td colspan="7">No applications are waiting for credit review.</td></tr>';
        return;
    }

    applications.forEach(application => {
        const row = document.createElement("tr");

        [
            application.applicationNumber || "-",
            application.customerName || "-",
            application.product || "-",
            formatCurrency(application.amount),
            formatCurrency(application.emi),
            application.foir !== null && application.foir !== undefined
                ? Number(application.foir).toFixed(3) + "%"
                : "Not available"
        ].forEach(value => {
            const cell = document.createElement("td");
            cell.textContent = value;
            row.appendChild(cell);
        });

        const actionCell = document.createElement("td");
        const reviewButton = document.createElement("button");

        reviewButton.type = "button";
        reviewButton.className = "text-btn";
        reviewButton.textContent = "Review";

        reviewButton.addEventListener("click", event => {
            event.preventDefault();
            event.stopPropagation();

            selectReviewApplication(application);
        });

        actionCell.appendChild(reviewButton);
        row.appendChild(actionCell);
        table.appendChild(row);
    });
}

async function selectReviewApplication(application) {
    selectedReviewApplication = application;

    const applicationNumber = application.applicationNumber;

    if (!applicationNumber) {
        showReviewMessage("Application number is missing.", true);
        return;
    }

    document.getElementById("selectedReviewNumber").textContent =
        applicationNumber;

    document.getElementById("reviewApplicationNumber").textContent =
        applicationNumber;

    document.getElementById("reviewCustomerName").textContent =
        application.customerName || "-";

    document.getElementById("reviewProduct").textContent =
        application.product || "-";

    document.getElementById("reviewAmount").textContent =
        formatCurrency(application.amount);

    document.getElementById("reviewTenure").textContent =
        (application.tenure ?? "-") + " Months";

    [
        "reviewIncome",
        "reviewObligations",
        "reviewEmi",
        "reviewFoir",
        "reviewInterestRate",
        "reviewEligibility"
    ].forEach(id => {
        document.getElementById(id).textContent = "Loading...";
    });

    document.getElementById("reviewerRemarks").value = "";

    document.getElementById("approveReviewBtn").disabled = true;
    document.getElementById("rejectReviewBtn").disabled = true;

    showReviewMessage("Loading application assessment...", false);

    try {
        const response = await fetch(
            `/api/credit-review/by-number/${encodeURIComponent(applicationNumber)}/details`
        );

        const details = await readResponse(response);

        if (!response.ok) {
            throw new Error(
                getErrorMessage(details, "Unable to load application details.")
            );
        }

        if (
            !selectedReviewApplication ||
            selectedReviewApplication.applicationNumber !== applicationNumber
        ) {
            return;
        }

        selectedReviewApplication = {
            ...application,
            ...details
        };

        document.getElementById("reviewApplicationNumber").textContent =
            details.applicationNumber || applicationNumber;

        document.getElementById("reviewCustomerName").textContent =
            details.customerName || "-";

        document.getElementById("reviewProduct").textContent =
            details.product || "-";

        document.getElementById("reviewAmount").textContent =
            formatCurrency(details.amount);

        document.getElementById("reviewTenure").textContent =
            (details.tenure ?? "-") + " Months";

        document.getElementById("reviewIncome").textContent =
            formatCurrency(details.monthlyIncome);

        document.getElementById("reviewObligations").textContent =
            formatCurrency(details.existingMonthlyObligations);

        document.getElementById("reviewEmi").textContent =
            formatCurrency(details.emi);

        document.getElementById("reviewFoir").textContent =
            details.foir !== null && details.foir !== undefined
                ? Number(details.foir).toFixed(3) + "%"
                : "Not available";

        document.getElementById("reviewInterestRate").textContent =
            details.annualInterestRate !== null &&
            details.annualInterestRate !== undefined
                ? Number(details.annualInterestRate).toFixed(2) + "%"
                : "Not available";

        document.getElementById("reviewEligibility").textContent =
            details.eligible
                ? "Eligible — " + (
                    details.eligibilityReasons ||
                    "All eligibility rules passed"
                )
                : "Not Eligible — " + (
                    details.eligibilityReasons ||
                    "Eligibility criteria not met"
                );

        const statusBadge =
            document.getElementById("reviewStatusBadge");

        statusBadge.textContent = details.status || "UNDER_REVIEW";
        statusBadge.className = "status review";

        if (details.status !== "UNDER_REVIEW") {
            showReviewMessage(
                "This application is no longer pending review.",
                true
            );
            return;
        }

        document.getElementById("approveReviewBtn").disabled = false;
        document.getElementById("rejectReviewBtn").disabled = false;

        showReviewMessage(
            "Assessment loaded successfully. Review the details before making a decision.",
            false
        );

    } catch (error) {
        console.error("Review details error:", error);
        showReviewMessage(error.message, true);
    }
}

function clearReviewDetails() {
    selectedReviewApplication = null;

    [
        "selectedReviewNumber",
        "reviewApplicationNumber",
        "reviewCustomerName",
        "reviewProduct",
        "reviewAmount",
        "reviewTenure",
        "reviewIncome",
        "reviewObligations",
        "reviewEmi",
        "reviewFoir",
        "reviewInterestRate",
        "reviewEligibility"
    ].forEach(id => {
        const element = document.getElementById(id);

        if (element) {
            element.textContent = "-";
        }
    });

    const statusBadge = document.getElementById("reviewStatusBadge");

    if (statusBadge) {
        statusBadge.textContent = "Not Selected";
        statusBadge.className = "status draft";
    }

    const remarks = document.getElementById("reviewerRemarks");

    if (remarks) {
        remarks.value = "";
    }

    document.getElementById("approveReviewBtn").disabled = true;
    document.getElementById("rejectReviewBtn").disabled = true;
}

function showReviewMessage(message, isError) {
    const element = document.getElementById("reviewMessage");
    if (!element) return;

    element.textContent = message;

    element.className = isError
        ? "form-message error"
        : "form-message";
}

async function submitCreditDecision(decision) {
    if (!selectedReviewApplication) {
        showReviewMessage("Please select an application first.", true);
        return;
    }

    const applicationId = selectedReviewApplication.applicationId;

    if (!applicationId) {
        showReviewMessage(
            "Application ID is missing. Please select the application again.",
            true
        );
        return;
    }

    const decisionReason =
        document.getElementById("reviewerRemarks").value.trim();

    if (!decisionReason) {
        showReviewMessage(
            "Please enter review remarks before submitting your decision.",
            true
        );

        document.getElementById("reviewerRemarks").focus();
        return;
    }

    const backendDecision =
        decision === "APPROVED" ? "APPROVE" : "REJECT";

    const confirmationText =
        backendDecision === "APPROVE" ? "approve" : "reject";

    if (!confirm(
        `Are you sure you want to ${confirmationText} this application?`
    )) {
        return;
    }

    const approveButton =
        document.getElementById("approveReviewBtn");

    const rejectButton =
        document.getElementById("rejectReviewBtn");

    approveButton.disabled = true;
    rejectButton.disabled = true;

    showReviewMessage("Submitting credit decision...", false);

    try {
        const response = await fetch(
            `/api/credit-review/${applicationId}`,
            {
                method: "POST",
                headers: {
                    "Content-Type": "application/json"
                },
                body: JSON.stringify({
                    reviewerCode: REVIEWER_CODE,
                    decision: backendDecision,
                    decisionReason: decisionReason
                })
            }
        );

        const result = await readResponse(response);

        if (!response.ok) {
            throw new Error(
                getErrorMessage(
                    result,
                    `Credit decision failed (HTTP ${response.status})`
                )
            );
        }

        showReviewMessage(
            result.message || "Credit review completed successfully.",
            false
        );

        selectedReviewApplication = null;

        await loadReviewApplications();
        await loadDashboard();
        await loadApplications();

    } catch (error) {
        console.error("Credit decision error:", error);

        showReviewMessage(error.message, true);

        approveButton.disabled = false;
        rejectButton.disabled = false;
    }
}

// ---------------- REPORTS ----------------

function updateReportFilters() {
    const reportType = document.getElementById("reportType")?.value;

    document.getElementById("reportProductField")
        ?.classList.toggle("hidden", reportType !== "applications");

    document.getElementById("reportStatusField")
        ?.classList.toggle("hidden", reportType !== "applications");

    document.getElementById("reportFromField")
        ?.classList.toggle("hidden", reportType !== "daily-disbursements");

    document.getElementById("reportToField")
        ?.classList.toggle("hidden", reportType !== "daily-disbursements");
}

async function loadReport() {
    const reportType = document.getElementById("reportType").value;
    const config = reportConfigurations[reportType];

    const message = document.getElementById("reportMessage");
    const tableHead = document.getElementById("reportTableHead");
    const tableBody = document.getElementById("reportTableBody");

    if (!config) {
        message.textContent = "Invalid report selection.";
        return;
    }

    let endpoint = config.endpoint;
    const params = new URLSearchParams();

    if (reportType === "applications") {
        const product = document.getElementById("reportProduct").value;
        const status = document.getElementById("reportStatus").value;

        if (product) params.append("product", product);
        if (status) params.append("status", status);
    }

    if (reportType === "daily-disbursements") {
        const fromDate = document.getElementById("reportFromDate").value;
        const toDate = document.getElementById("reportToDate").value;

        if (!fromDate || !toDate) {
            message.textContent =
                "Please select both From Date and To Date.";
            return;
        }

        if (fromDate > toDate) {
            message.textContent =
                "From Date cannot be later than To Date.";
            return;
        }

        params.append("fromDate", fromDate);
        params.append("toDate", toDate);
    }

    if (params.toString()) {
        endpoint += "?" + params.toString();
    }

    message.textContent = "Generating report...";

    tableHead.innerHTML = "";
    tableBody.innerHTML =
        "<tr><td>Loading report data...</td></tr>";

    document.getElementById("csvExportBtn").disabled = true;
    document.getElementById("pdfExportBtn").disabled = true;

    const pdfDownloadButton = document.getElementById("pdfDownloadBtn");

    if (pdfDownloadButton) {
        pdfDownloadButton.disabled = true;
    }

    try {
        const response = await fetch(endpoint);
        const result = await readResponse(response);

        if (!response.ok) {
            throw new Error(
                getErrorMessage(
                    result,
                    "Report API returned HTTP " + response.status
                )
            );
        }

        let rows = [];

        if (Array.isArray(result)) {
            rows = result;
        } else if (Array.isArray(result.data)) {
            rows = result.data;
        } else if (Array.isArray(result.applications)) {
            rows = result.applications;
        } else if (Array.isArray(result.reports)) {
            rows = result.reports;
        }

        currentReportData = rows;
        currentReportTitle = config.title;
        currentReportType = reportType;
        currentReportFilters = params.toString();

        renderReportTable(rows);

        document.getElementById("reportResultTitle").textContent =
            config.title;

        document.getElementById("reportResultDescription").textContent =
            config.description;

        document.getElementById("printReportTitle").textContent =
            config.title;

        document.getElementById("printGeneratedDate").textContent =
            "Generated: " + new Date().toLocaleString("en-IN");

        document.getElementById("reportRecordCount").textContent =
            rows.length + (rows.length === 1 ? " record" : " records");

        message.textContent = rows.length
            ? "Report generated successfully."
            : "Report generated successfully. No records found.";

        document.getElementById("csvExportBtn").disabled =
            rows.length === 0;

        document.getElementById("pdfExportBtn").disabled =
            rows.length === 0;

        if (pdfDownloadButton) {
            pdfDownloadButton.disabled = rows.length === 0;
        }

    } catch (error) {
        console.error("Report error:", error);

        currentReportData = [];

        tableHead.innerHTML = "<tr><th>Report</th></tr>";

        tableBody.innerHTML =
            "<tr><td>Unable to generate report.</td></tr>";

        message.textContent = error.message;
    }
}

function renderReportTable(rows) {
    const tableHead = document.getElementById("reportTableHead");
    const tableBody = document.getElementById("reportTableBody");

    tableHead.innerHTML = "";
    tableBody.innerHTML = "";

    const columns = rows.length
        ? Object.keys(rows[0])
        : [];

    const headerRow = document.createElement("tr");

    columns.forEach(column => {
        const th = document.createElement("th");
        th.textContent = column.replace(/_/g, " ");
        headerRow.appendChild(th);
    });

    tableHead.appendChild(headerRow);

    if (!rows.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");

        cell.colSpan = Math.max(columns.length, 1);
        cell.textContent = "No records found for this report.";

        row.appendChild(cell);
        tableBody.appendChild(row);

        return;
    }

    rows.forEach(record => {
        const row = document.createElement("tr");

        columns.forEach(column => {
            const cell = document.createElement("td");
            cell.textContent = record[column] ?? "-";
            row.appendChild(cell);
        });

        tableBody.appendChild(row);
    });
}

function exportReportCSV() {
    if (!currentReportData.length) {
        alert("Generate a report with records before exporting.");
        return;
    }

    const columns = Object.keys(currentReportData[0]);

    const escapeCSV = value =>
        '"' + String(value ?? "").replace(/"/g, '""') + '"';

    const header = columns.map(escapeCSV).join(",");

    const rows = currentReportData.map(record =>
        columns.map(column => escapeCSV(record[column])).join(",")
    );

    const blob = new Blob(
        ["\uFEFF" + [header, ...rows].join("\r\n")],
        { type: "text/csv;charset=utf-8;" }
    );

    downloadBlob(blob, makeFileName(currentReportTitle) + ".csv");
}

function exportReportPDF() {
    if (!currentReportData.length) {
        alert("Generate a report with records before exporting.");
        return;
    }

    document.getElementById("printReportTitle").textContent =
        currentReportTitle;

    document.getElementById("printGeneratedDate").textContent =
        "Generated: " + new Date().toLocaleString("en-IN");

    window.print();
}

function exportReportPdfFile() {
    if (!currentReportType) {
        alert("Generate a report before exporting.");
        return;
    }

    const params = new URLSearchParams();

    params.append("report", currentReportType);

    if (currentReportFilters) {
        new URLSearchParams(currentReportFilters).forEach((value, key) => {
            params.append(key, value);
        });
    }

    window.location.href =
        "/api/reports/export/pdf?" + params.toString();
}

function downloadBlob(blob, filename) {
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");

    link.href = url;
    link.download = filename;

    document.body.appendChild(link);
    link.click();
    link.remove();

    URL.revokeObjectURL(url);
}

function makeFileName(title) {
    return String(title || "report")
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, "_")
        .replace(/^_|_$/g, "");
}

// ---------------- PAGE NAVIGATION ----------------

function showPage(page) {
    const pageIds = [
        "dashboardPage",
        "applicationsPage",
        "customersPage",
        "reviewPage",
        "reportsPage",
        "placeholderPage"
    ];

    pageIds.forEach(id => {
        document.getElementById(id)?.classList.add("hidden");
    });

    const titles = {
        dashboard: "Dashboard",
        applications: "Applications",
        customers: "Customers",
        review: "Credit Review",
        reports: "Reports"
    };

    const descriptions = {
        dashboard: "Welcome back! Here's your loan operations overview.",
        applications: "Search and manage all loan applications.",
        customers: "View and manage customer information.",
        review: "Review applications and make credit decisions.",
        reports: "Generate and export loan operations reports."
    };

    document.getElementById("pageTitle").textContent =
        titles[page] || "Dashboard";

    document.getElementById("pageDescription").textContent =
        descriptions[page] || "";

    if (page === "dashboard") {
        showElement("dashboardPage");
        loadDashboard();

    } else if (page === "applications") {
        showElement("applicationsPage");
        setupNewApplicationButton();
        loadApplications();

    } else if (page === "customers") {
        showElement("customersPage");
        loadCustomers();

    } else if (page === "review") {
        showElement("reviewPage");
        loadReviewApplications();

    } else if (page === "reports") {
        showElement("reportsPage");
        updateReportFilters();

    } else {
        showElement("placeholderPage");

        const placeholderTitle =
            document.getElementById("placeholderTitle");

        if (placeholderTitle) {
            placeholderTitle.textContent = "Coming Soon";
        }
    }

    document.querySelectorAll("nav a[data-page]").forEach(link => {
        link.classList.toggle("active", link.dataset.page === page);
    });
}

// ---------------- INITIALIZATION ----------------

document.addEventListener("DOMContentLoaded", function() {

    document.querySelectorAll("nav a[data-page]").forEach(link => {
        link.addEventListener("click", function(event) {
            event.preventDefault();
            showPage(this.dataset.page);
        });
    });

    document.getElementById("searchInput")?.addEventListener(
        "input",
        filterApplications
    );

    document.getElementById("statusFilter")?.addEventListener(
        "change",
        filterApplications
    );

    document.getElementById("productFilter")?.addEventListener(
        "change",
        filterApplications
    );

    document.getElementById("reportType")?.addEventListener(
        "change",
        updateReportFilters
    );

    document.getElementById("customerSearchInput")?.addEventListener(
        "input",
        filterCustomers
    );

    document.getElementById("customerForm")?.addEventListener(
        "submit",
        saveCustomer
    );

    document.getElementById("reviewSearchInput")?.addEventListener(
        "input",
        filterReviewApplications
    );

    // Set up the Applications-only button and form.
    setupNewApplicationButton();

    // Load the dashboard when the website opens.
    loadDashboard();
});
