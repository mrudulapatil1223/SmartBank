package io.smartbank.automation.reports;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ExcelReportGenerator {
    private ExcelReportGenerator() {}

    static void write(Path path, ReportManager.Run run) throws IOException {
        try (var workbook = new XSSFWorkbook(); var stream = Files.newOutputStream(path)) {
            var header = workbook.createCellStyle();
            header.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(font);
            var summary = sheet(workbook, header, "Execution Summary", "Metric", "Value");
            row(summary, ReportManager.PROJECT, ReportManager.AUTHOR);
            row(summary, "Suite", run.suite());
            row(summary, "Started", run.started());
            row(summary, "Duration (ms)", run.duration());
            row(summary, "Status", run.status());
            row(summary, "Environment", run.environment());
            row(summary, "Browser", run.browser());
            row(summary, "Total tests", run.total());
            row(summary, "Setup failures", run.count("Failed") - run.failedTests());
            for (String status : List.of("Passed", "Failed", "Skipped")) {
                row(summary, status, run.rows().stream().filter(test -> !test.layer().equals("Setup") && test.status().equals(status)).count());
            }
            row(summary, "Pass percentage", run.percentage());
            for (String layer : List.of("UI", "API", "DB", "INT")) {
                row(summary, layer + " total", run.rows().stream().filter(test -> test.layer().equals(layer)).count());
            }
            var results = sheet(workbook, header, "Test Results", "Case", "Scenario", "Layer", "Status", "Duration (ms)", "Browser");
            var reconciliation = sheet(workbook, header, "Transaction Reconciliation", "Case", "Reference", "Layer",
                    "Rule", "Expected", "Actual", "Difference", "Matched", "Controlled", "Reason", "Failure screenshot");
            var evidence = sheet(workbook, header, "Failed Evidence", "Case", "Classification", "Reason", "Screenshot", "Execution log");
            for (var test : run.rows()) {
                row(results, test.id(), test.title(), test.layer(), test.status(), test.duration(), test.browser());
                if (test.reconciliation() != null) {
                    for (var check : test.reconciliation().checks()) {
                        row(reconciliation, test.id(), check.reference(), check.layer(), check.rule(), check.expected(),
                                check.actual(), check.difference(), check.passed(), test.controlled(), check.reason(), test.screenshot());
                    }
                }
                if (test.status().equals("Failed")) row(evidence, test.id(), test.category(), test.reason(),
                        test.screenshot(), String.join("\n", test.logs()));
            }
            for (Sheet sheet : workbook) {
                for (int i = 0; i < sheet.getRow(0).getLastCellNum(); i++) {
                    sheet.autoSizeColumn(i);
                    sheet.setColumnWidth(i, Math.min(17500, Math.max(3200, sheet.getColumnWidth(i) + 640)));
                }
            }
            workbook.write(stream);
        }
    }

    private static Sheet sheet(XSSFWorkbook workbook, CellStyle header, String name, String... columns) {
        Sheet sheet = workbook.createSheet(name);
        var row = sheet.createRow(0);
        for (int i = 0; i < columns.length; i++) {
            var cell = row.createCell(i);
            cell.setCellValue(columns[i]);
            cell.setCellStyle(header);
        }
        sheet.createFreezePane(0, 1);
        return sheet;
    }

    private static void row(Sheet sheet, Object... values) {
        var row = sheet.createRow(sheet.getLastRowNum() + 1);
        for (int i = 0; i < values.length; i++) {
            var cell = row.createCell(i);
            Object value = values[i];
            if (value instanceof Number number) cell.setCellValue(number.doubleValue());
            else if (value instanceof Boolean truth) cell.setCellValue(truth);
            else {
                String text = value.toString();
                cell.setCellValue(text.substring(0, Math.min(32767, text.length())));
            }
        }
    }
}
