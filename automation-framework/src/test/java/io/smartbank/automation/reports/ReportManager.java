package io.smartbank.automation.reports;

import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.reporter.JsonFormatter;
import io.smartbank.automation.config.ConfigurationReader;
import io.smartbank.automation.utilities.TransactionReconciliationEngine.Result;
import org.testng.ISuite;
import org.testng.ITestResult;
import org.testng.Reporter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class ReportManager {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    static final String PROJECT = "SmartBank – Intelligent Banking Automation Framework";
    static final String AUTHOR = "Mrudula Patil";

    record TestRow(String id, String title, String layer, String status, long duration, String category,
                   String reason, String browser, List<String> logs, Result reconciliation,
                   boolean controlled, String screenshot, byte[] image) {}

    record Run(String suite, String started, long duration, String environment, String browser, List<TestRow> rows) {
        long count(String status) { return rows.stream().filter(row -> row.status().equals(status)).count(); }
        long total() { return rows.stream().filter(row -> !row.layer().equals("Setup")).count(); }
        long failedTests() { return count("Failed") - (rows.size() - total()); }
        String percentage() {
            return String.format(Locale.ROOT, "%.1f%%", total() == 0 ? 0 : 100.0 * count("Passed") / total());
        }
        String status() {
            if (count("Failed") > 0) return "Failed";
            if (rows.isEmpty()) return "No tests";
            return count("Skipped") > 0 ? "Incomplete" : "Passed";
        }
    }

    private ReportManager() {}

    public static void generate(List<ISuite> suites) {
        var directory = Path.of("target", "execution-reports",
                DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(IST).format(Instant.now()) +
                        "-" + UUID.randomUUID().toString().substring(0, 8));
        try {
            Files.createDirectories(directory);
            List<TestRow> rows = new ArrayList<>();
            long start = Long.MAX_VALUE;
            long end = 0;
            for (ISuite suite : suites) {
                for (var result : suite.getResults().values()) {
                    var context = result.getTestContext();
                    start = Math.min(start, context.getStartDate().getTime());
                    end = Math.max(end, context.getEndDate().getTime());
                    for (var test : context.getPassedTests().getAllResults()) rows.add(row(test, "Passed", directory));
                    for (var test : context.getFailedTests().getAllResults()) rows.add(row(test, "Failed", directory));
                    for (var test : context.getSkippedTests().getAllResults()) rows.add(row(test, "Skipped", directory));
                    for (var config : context.getFailedConfigurations().getAllResults()) rows.add(row(config, "Failed", directory));
                }
            }
            rows.sort(Comparator.comparing(TestRow::id));
            if (start == Long.MAX_VALUE) start = end = System.currentTimeMillis();
            String browser = rows.stream().map(TestRow::browser).filter(value -> !value.isBlank()).distinct()
                    .collect(java.util.stream.Collectors.joining(", "));
            if (browser.isBlank()) browser = "No browser recorded";
            else browser += ConfigurationReader.headless() ? " (headless)" : " (headed)";
            var run = new Run(suites.stream().map(ISuite::getName).collect(java.util.stream.Collectors.joining(", ")),
                    DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss 'IST'").withZone(IST).format(Instant.ofEpochMilli(start)),
                    end - start, System.getProperty("os.name") + " / Java " + Runtime.version().feature() +
                            " / " + host(), browser, List.copyOf(rows));
            Files.writeString(directory.resolve("dashboard.html"), html(run));
            ExcelReportGenerator.write(directory.resolve("execution.xlsx"), run);
            Files.writeString(directory.resolve("execution.log"), logs(run));
            extent(directory, run);
            System.out.println("SmartBank reports: " + directory.toAbsolutePath());
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Could not write execution reports", failure);
        }
    }

    private static String host() {
        var uri = java.net.URI.create(ConfigurationReader.url());
        return uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
    }

    private static TestRow row(ITestResult result, String status, Path directory) throws IOException {
        String description = result.getMethod().getDescription();
        String[] fields = description == null ? new String[0] : description.split(" ", 2);
        String id = fields.length == 2 ? fields[0] : "Configuration";
        String title = fields.length == 2 ? fields[1] : result.getName();
        String layer = id.startsWith("SB-") ? id.split("-")[1] : "Setup";
        Throwable failure = result.getThrowable();
        String category = category(failure);
        String reason = failure == null ? "" : failure instanceof AssertionError
                ? safe(failure.getMessage()) : failure.getClass().getSimpleName() + " (" + category + ")";
        byte[] image = (byte[]) result.getAttribute("screenshot");
        String screenshot = "";
        if (image != null && status.equals("Failed")) {
            Files.createDirectories(directory.resolve("evidence"));
            screenshot = "evidence/" + id + "-" + UUID.randomUUID().toString().substring(0, 8) + ".png";
            Files.write(directory.resolve(screenshot), image);
        }
        return new TestRow(id, title, layer, status, Math.max(0, result.getEndMillis() - result.getStartMillis()),
                category, reason, java.util.Objects.toString(result.getAttribute("browser"), ""), Reporter.getOutput(result),
                (Result) result.getAttribute("reconciliation"), Boolean.TRUE.equals(result.getAttribute("controlledMismatch")),
                screenshot, screenshot.isBlank() ? null : image);
    }

    private static String category(Throwable error) {
        if (error == null) return "";
        if (error instanceof AssertionError) return "Assertion";
        if (error instanceof org.openqa.selenium.TimeoutException) return "Browser wait";
        if (error instanceof org.openqa.selenium.WebDriverException) return "Browser infrastructure";
        if (error instanceof java.net.ConnectException) return "Application connectivity";
        if (error.getMessage() != null && error.getMessage().startsWith("JDBC")) return "Database infrastructure";
        return "Execution error";
    }

    private static String safe(String value) {
        if (value == null) return "";
        return value.replaceAll("(?im)(authorization|cookie|password|token)[\"']?\\s*[:=]\\s*[^\\r\\n]+", "$1=[masked]")
                .replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
    }

    private static void extent(Path directory, Run run) {
        var extent = new ExtentReports();
        extent.attachReporter(new JsonFormatter(directory.resolve("extent.json").toString()));
        extent.setSystemInfo("Project", PROJECT);
        extent.setSystemInfo("Author", AUTHOR);
        for (var row : run.rows()) {
            var test = extent.createTest(row.id() + " " + row.title()).assignCategory(row.layer());
            row.logs().forEach(test::info);
            switch (row.status()) {
                case "Passed" -> test.pass("Passed");
                case "Failed" -> test.fail(row.category() + " " + row.reason());
                default -> test.skip(row.reason());
            }
        }
        extent.flush();
    }

    private static String logs(Run run) {
        var logs = new StringBuilder(run.suite()).append(" | ").append(run.started()).append('\n');
        for (var row : run.rows()) {
            logs.append(row.id()).append(" status=").append(row.status()).append(" ms=").append(row.duration()).append('\n');
            row.logs().forEach(log -> logs.append("  ").append(log).append('\n'));
            if (!row.reason().isEmpty()) logs.append("  ").append(row.reason()).append('\n');
        }
        return logs.toString();
    }

    private static String html(Run run) {
        var html = new StringBuilder("""
            <!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>SmartBank execution dashboard</title><style>
            :root{font:16px/1.5 system-ui,sans-serif;color:#102c2b;background:#f3f6f3}
            body{margin:0}header{background:#102c2b;color:white;padding:2rem max(5vw,1rem)}
            h1{margin:0;font-size:clamp(1.6rem,4vw,2.7rem)}h2{margin:0 0 1rem}p{margin:.45rem 0}
            main{width:min(1400px,92vw);margin:2rem auto}.cards,.charts{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:.8rem}
            .card,section{background:white;border:1px solid #d5ded8;border-radius:.75rem;padding:1rem}
            .card strong{display:block;font-size:1.6rem}.card span{color:#405e56}section{margin-top:1rem}
            .table{overflow:auto}table{border-collapse:collapse;width:100%;text-align:left}
            th,td{border-bottom:1px solid #d5ded8;padding:.55rem;vertical-align:top}
            th{background:#e3eee8}td:first-child{white-space:nowrap}
            .Passed{color:#006344}.Failed{color:#a62034}.Skipped,.Incomplete{color:#785400}
            meter{width:100%;height:1.2rem}img{display:block;max-width:min(100%,1000px);margin:.75rem 0}
            summary{cursor:pointer}pre{white-space:pre-wrap;overflow-wrap:anywhere}.meta{color:#c9e5d8}
            </style></head><body><header>
            """);
        html.append("<h1>").append(escape(PROJECT)).append("</h1><p>").append(escape(AUTHOR))
                .append("</p><p class=meta>").append(escape(run.suite())).append(" · ").append(escape(run.started()))
                .append(" · ").append(run.duration()).append(" ms</p><p class=meta>")
                .append(escape(run.environment())).append(" · ").append(escape(run.browser())).append("</p></header><main><div class=cards>");
        card(html, "Execution status", run.status());
        card(html, "Total tests", run.total());
        card(html, "Passed", run.count("Passed"));
        card(html, "Failed", run.failedTests());
        card(html, "Skipped", run.count("Skipped"));
        long setup = run.rows().stream().filter(row -> row.layer().equals("Setup")).count();
        if (setup > 0) card(html, "Setup failures", setup);
        card(html, "Pass percentage", run.percentage());
        html.append("</div><section><h2>Coverage by layer</h2><div class=charts>");
        for (String layer : List.of("UI", "API", "DB", "INT")) {
            long total = run.rows().stream().filter(row -> row.layer().equals(layer)).count();
            long passed = run.rows().stream().filter(row -> row.layer().equals(layer) && row.status().equals("Passed")).count();
            html.append("<div><strong>").append(layer).append("</strong><br><meter aria-label=\"")
                    .append(layer).append(" tests passed\" max=").append(Math.max(1, total))
                    .append(" value=").append(passed).append("></meter><p>").append(passed).append(" / ").append(total)
                    .append(" passed</p></div>");
        }
        html.append("</div></section><section><h2>Test results</h2><div class=table><table><thead><tr>")
                .append("<th>Case</th><th>Scenario</th><th>Status</th><th>Duration (ms)</th><th>Evidence</th>")
                .append("</tr></thead><tbody>");
        for (var row : run.rows()) {
            html.append("<tr><td>").append(escape(row.id())).append("</td><td>").append(escape(row.title()))
                    .append("</td><td class=").append(row.status()).append(">").append(row.status())
                    .append("</td><td>").append(row.duration()).append("</td><td>");
            if (!row.logs().isEmpty()) html.append("<details><summary>Execution log</summary><pre>")
                    .append(escape(String.join("\n", row.logs()))).append("</pre></details>");
            if (row.status().equals("Failed")) {
                html.append("<p>").append(escape(row.category() + " · " + row.reason())).append("</p>");
                if (row.image() != null) html.append("<details><summary>Failure screenshot</summary><img alt=\"Failure evidence\" src=\"data:image/png;base64,")
                        .append(Base64.getEncoder().encodeToString(row.image())).append("\"></details>");
            }
            html.append("</td></tr>");
        }
        html.append("</tbody></table></div></section><section><h2>Transaction reconciliation</h2>");
        if (run.rows().stream().noneMatch(row -> row.reconciliation() != null)) html.append("<p>No reconciliation observed in this run.</p>");
        for (var row : run.rows()) {
            if (row.reconciliation() == null) continue;
            var result = row.reconciliation();
            html.append("<details open><summary>").append(escape(row.id() + " · " + result.reference()))
                    .append(row.controlled() ? " · Controlled mismatch" : result.passed() ? " · Reconciled" : " · Mismatch")
                    .append("</summary><div class=table><table><thead><tr><th>Layer</th><th>Rule</th><th>Expected</th>")
                    .append("<th>Actual</th><th>Difference</th><th>Outcome</th></tr></thead><tbody>");
            for (var check : result.checks()) {
                html.append("<tr><td>").append(check.layer()).append("</td><td>").append(escape(check.rule()))
                        .append("</td><td>").append(escape(check.expected())).append("</td><td>")
                        .append(escape(check.actual())).append("</td><td>").append(escape(check.difference()))
                        .append("</td><td class=").append(check.passed() ? "Passed>Matched" : "Failed>" + escape(check.reason())).append("</td></tr>");
            }
            html.append("</tbody></table></div></details>");
        }
        return html.append("</section></main></body></html>").toString();
    }

    private static void card(StringBuilder html, String label, Object value) {
        html.append("<div class=card><span>").append(escape(label)).append("</span><strong>")
                .append(escape(value.toString())).append("</strong></div>");
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
