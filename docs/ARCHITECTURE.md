# Architecture

## Application

`BankApi` defines the JSON endpoints and resolves the session before reading or changing account state. New logins replace the existing server-side session. Passwords are BCrypt hashes. Account details, histories, deposits, and the transfer source require ownership. A transfer may credit an account owned by a different fictional customer.

| Operation | Endpoint | Successful status |
| --- | --- | --- |
| Register | POST /api/customers | 201 |
| Sign in, inspect session, sign out | POST, GET, DELETE /api/session | 200, 200, 204 |
| Create, list, read accounts | POST /api/accounts, GET /api/accounts, GET /api/accounts/{id} | 201, 200, 200 |
| Deposit | POST /api/accounts/{id}/deposits | 201 |
| Transfer | POST /api/transfers | 201 |
| History and entry details | GET /api/accounts/{id}/transactions and /{reference} | 200 |
| Application readiness | GET /actuator/health | 200 |

Transfer bodies contain `sender`, `receiver`, `amount`, and `key`. A duplicate customer and request key produces HTTP 409. An insufficient balance produces HTTP 422. Amounts in responses are decimal strings, which keeps the full precision available to JavaScript and Java.

`Bank` holds the database transaction boundary. It locks both account rows in increasing account ID order, checks ownership and balance, and writes the transaction, ledger entries, and balances in one commit. A rejected request rolls back any writes made inside that transaction. MySQL stores balances and amounts as DECIMAL(19,2). Deposits create one credit entry, while transfers create a debit and a credit with the same reference. The UI uses integer cents for formatting and totals.

## Automation

TestNG suites select tests by layer or group. `BaseTest` creates unique customers and accounts through the API. Each browser belongs to the current worker through `DriverFactory`. `BankPages` models the routes and forms with named page objects and explicit waits. `ApiClient` handles session cookies and HTTP specifications. `DatabaseUtils` uses prepared statements, read-only connections, and result sets scoped to each query.

The reconciliation engine is a pure Java calculation. Its inputs carry one transaction reference, starting amounts, and layer observations for both accounts. It compares sender balance, receiver balance, combined balance, and the count, direction, amount, reference, and status of both entries. `ReconciliationTest` collects the observations independently and attaches the results to TestNG.

`ExecutionListener` captures failure screenshots before the browser is closed. It records browser error counts where supported and avoids copying raw console messages to public evidence. `ReportManager` writes a standalone HTML dashboard, logs, and the ExtentReports JSON model. `ExcelReportGenerator` writes four workbook sheets. Test IDs stay consistent across reports and documentation.

## Boundaries

The system uses one currency and a disposable database. Deposits provide fictional test funding. There is no connection to payment rails. Session cookies assume a local HTTP origin. The database role is scoped to the demo schema. Automated JDBC validation opens connections in read-only mode. Fixture accounts persist so their ledger remains internally consistent, and tests never reuse their balances.

The SPA loads transaction histories for a customer to compute the dashboard totals. A larger application would move aggregate calculations to the API and paginate the history. The demo assumes one application instance during database initialization and seeding.

## Dependency security

The December 2026 update moved from Spring Boot 3.5.8 and embedded Tomcat 10.1.49 to Spring Boot 4.0.10 and Tomcat 11.0.30 on Java 17. The Tomcat version property aligns the embedded core, expression language, and WebSocket libraries. The resolved Tomcat version is outside the affected ranges for CVE-2026-24733 and CVE-2025-66614, including the later SNI fix. The web module uses the Spring Boot 4 MVC starter. The automation module uses REST Assured 6.3.0 with the Groovy 5 runtime managed by Spring Boot. [Spring Boot 4.0.10 release](https://spring.io/blog/2026/11/20/spring-boot-4-0-10-available-now/) · [Apache Tomcat security advisories](https://tomcat.apache.org/security-11.html)

The dependency review also updated OpenTelemetry, Guava, and Rhino where the resolved versions matched advisories. Guava and Rhino are confined to the automation module. The post-upgrade OSV check queried 147 distinct resolved Maven coordinates across the application and test modules and returned zero matches on December 10, 2026. This check covers Maven dependencies and does not audit the Docker base images or GitHub Actions runtime. [OSV](https://osv.dev/)
