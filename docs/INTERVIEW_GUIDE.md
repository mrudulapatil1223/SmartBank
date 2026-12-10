# Interview guide

Show the dashboard, make a fictional transfer, and follow its reference to the sender debit and receiver credit. Then open the integration report and explain what the engine expected and what each observation showed.

| Class | Role |
| --- | --- |
| BaseTest and TestDataFactory | Unique fixture customers and accounts for parallel tests |
| ConfigurationReader | Target, browser, timeout, and database settings |
| DriverFactory and WaitUtils | Browser lifecycle and Selenium waits |
| BankPages | Route navigation, forms, and page values |
| ApiClient and DatabaseUtils | REST calls and read-only persistence checks |
| TransactionReconciliationEngine | Compares monetary invariants and ledger entries |
| ExecutionListener and ScreenshotUtils | Collect evidence before browser teardown |
| ReportManager and ExcelReportGenerator | Format TestNG outcomes for review |

### 1. Why keep the application and automation in separate modules?

The application can be built and deployed independently. Test dependencies stay in the automation module.

### 2. How do you explain the framework in two minutes?

Start with an isolated transfer, then show the same reference in the browser, API, and database. Explain how the engine calculates the expected balances and checks both ledger entries.

### 3. Why use Page Object Model?

BankPages owns locators, waits, and interactions. A UI test can describe a banking scenario without knowing the DOM.

### 4. What belongs in BaseTest?

Common fixture and driver entry points, plus predictable teardown. Each test still owns its assertions.

### 5. How does DriverFactory support parallel tests?

A ThreadLocal associates one browser with a worker. After each test, the browser quits and the reference is removed.

### 6. Why use explicit waits?

They wait for a visible or clickable condition and return as soon as it is met. Slow state transitions produce a useful timeout.

### 7. How is test data isolated?

TestDataFactory generates UUID-based emails and keys. Mutating scenarios create their own sender and receiver accounts.

### 8. How is money represented?

Java uses BigDecimal and MySQL uses DECIMAL(19,2). JSON responses carry decimal strings so the browser can render exact values.

### 9. What makes a transfer atomic?

Bank applies the transaction, ledger inserts, and both balance updates inside a Spring transaction. A failure rolls the writes back together.

### 10. Why are account rows locked in ID order?

Concurrent transfers acquire the same shared resources in a consistent order, reducing avoidable transfer deadlocks.

### 11. What prevents duplicate transfers?

A unique database constraint on the customer and request key rejects a repeat. The browser keeps the key while resubmitting an unchanged form.

### 12. How does the framework demonstrate rollback?

The database test submits an unfundable transfer, checks that the request has no transaction record, and verifies both balances.

### 13. How does ApiClient handle authentication?

It obtains a session cookie through a valid login and scopes it to one client instance. Request logs record route, status, and timing.

### 14. Where is JSON schema validation useful?

It checks response structure and types. Explicit assertions add business checks such as amount, direction, and ownership.

### 15. Why include JDBC checks?

They observe persisted balances and ledger entries independently of the API serialization and UI formatting.

### 16. How is JDBC access constrained?

DatabaseUtils uses read-only connections and prepared statements, and closes connections, statements, and result sets with try-with-resources.

### 17. What is the transfer conservation check?

Without a fee, the sender and receiver combined balance must equal their starting combined balance in every observed layer.

### 18. How does the controlled mismatch test work?

It adds 0.01 to a synthetic JDBC sender observation in memory and asserts that the sender and combined-balance checks report it.

### 19. What evidence is captured when a UI test fails?

The listener captures the current browser viewport before teardown. It logs the count of severe browser events where supported.

### 20. What is ExtentReports used for?

It builds a machine-readable result model. The custom offline HTML dashboard and Excel workbook use the same TestNG outcomes.

### 21. How do you diagnose a failure in CI?

Open the execution dashboard, find the failed case by ID, and check its classification, logs, screenshot, and reconciliation observations.

### 22. Where would you extend testing first?

Add high-contention transfer tests, then verify database state against the set of accepted transactions. Use distinct tests for ownership and rate limiting.

### 23. How would you avoid flaky reruns?

Use isolated data, explicit waits, and health checks. Investigate a failure before deciding whether infrastructure or application behavior caused it.
