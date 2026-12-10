# Execution guide

## Compose

Copy `.env.example` to `.env` and set the fictional local passwords. Run `docker compose up --build --wait` and check `http://127.0.0.1:8080/actuator/health` for `UP`. Port 3306 is published to localhost for JDBC. To use the same settings in your PowerShell process, run `Set-ExecutionPolicy -Scope Process RemoteSigned` if required and then `./scripts/import-env.ps1`. In Bash, export the settings defined in your local shell-compatible `.env` file before invoking Maven.

On Windows without Docker, enable WSL 2 and install the x86-64 Docker Desktop package with the WSL 2 backend. Start Docker Desktop and run `docker compose version` in a new PowerShell terminal before bringing up the stack. [Docker Desktop Windows installation](https://docs.docker.com/desktop/setup/install/windows-install/)

## Native MySQL

Install or unpack MySQL 8.4 and start it on loopback. Use a disposable instance and create the `smartbank` schema. For example, from an authenticated local MySQL administrative session, run the following with your own local demo password.

```sql
CREATE DATABASE smartbank;
CREATE USER 'smartbank'@'127.0.0.1' IDENTIFIED BY 'replace-with-local-demo-password';
GRANT ALL PRIVILEGES ON smartbank.* TO 'smartbank'@'127.0.0.1';
```

Set `DB_USER` and `DB_PASSWORD` in the process and optionally set `DEMO_PASSWORD` before the first run. From the project root, build the app and launch it in its own terminal with the same database variables.

```powershell
mvn -pl banking-app -am -DskipTests package
java -jar banking-app/target/banking-app-1.0.0.jar
```

Check readiness in a separate terminal with `Invoke-RestMethod 'http://127.0.0.1:8080/actuator/health'`. If you selected a different database host, port, or schema, set `DB_URL` in both the application and Maven test processes.

## Compile and test

```powershell
mvn -DskipTests package
mvn -pl automation-framework "-Dsuite=smoke" test
mvn -pl automation-framework "-Dsuite=api" test
mvn -pl automation-framework "-Dsuite=database" test
mvn -pl automation-framework "-Dsuite=regression" test
```

The suite XML files set `parallel="methods"` and `thread-count="3"`. If you set a custom server address, pass `-DbaseUrl=http://127.0.0.1:PORT` to the automation module. The default browser is headless Chrome. Set `-Dbrowser=firefox` or `-Dbrowser=edge` for other installed browsers, `-Dheadless=false` for headed mode, and `-DwaitSeconds=20` if the local host requires a longer explicit wait. Driver binaries can also be supplied through the Selenium `webdriver.*.driver` system properties. Pass `-DbrowserBinary=C:/path/to/browser.exe` if the browser is installed outside its default location.

## Evidence

Check the Maven exit code and the TestNG counts. Each run writes a timestamped folder beneath `automation-framework/target/execution-reports/`.

| File | Purpose |
| --- | --- |
| dashboard.html | Offline dashboard with layer breakdown, reconciliation, and embedded failure screenshots |
| execution.xlsx | Execution Summary, Test Results, Transaction Reconciliation, and Failed Evidence |
| extent.json | ExtentReports test results model |
| execution.log | Test IDs, elapsed time, and sanitized HTTP and JDBC diagnostics |
| evidence/*.png | Screenshots when a browser was available for a failed test |

A deliberate discrepancy appears in the reconciliation section under SB-INT-002. The test passes when it detects exactly the expected findings. The failed-evidence sheet is empty apart from its header after an all-green run.

For public evidence, review the dashboard, screenshot, workbook, and logs and share selected artifacts. The raw runs and environment file are gitignored. For cleanup, use `docker compose down` to stop the services. Adding `-v` deletes fictional records in the project volume. Use a dedicated MySQL database for native runs and reset it between sessions as needed.
