package io.smartbank.automation.tests.integration;

import io.smartbank.automation.base.BaseTest;
import io.smartbank.automation.utilities.DatabaseUtils;
import io.smartbank.automation.utilities.TransactionReconciliationEngine;
import io.smartbank.automation.utilities.TransactionReconciliationEngine.Observation;
import io.smartbank.automation.utilities.TransactionReconciliationEngine.Transfer;
import org.testng.Reporter;
import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.testng.Assert.*;

public class ReconciliationTest extends BaseTest {
    private final DatabaseUtils database = new DatabaseUtils();
    private final TransactionReconciliationEngine engine = new TransactionReconciliationEngine();

    @Test(description = "SB-INT-001 Real transfer reconciles across UI, API and JDBC", groups = "sanity")
    public void reconcilesTransfer() {
        var accounts = accounts("10000.00");
        var sender = accounts.sender();
        var receiver = accounts.receiver();
        long from = accounts.from();
        long to = accounts.to();
        var senderBefore = sender.api().account(from).balance();
        var receiverBefore = receiver.api().account(to).balance();

        var browser = pages();
        browser.login().submit(sender.customer());
        assertEquals(browser.dashboard().customer(), sender.customer().name());
        var transfer = browser.transfer();
        transfer.submit(from, to, "2000.15");
        String reference = transfer.reference();
        assertTrue(transfer.confirmation().contains("COMPLETED"), "Transfer confirmation must show completed");

        var senderUi = new BigDecimal(browser.account(from).balance());
        var debit = browser.history(from).transaction(reference, from).entry();
        browser.logout().awaitSignIn();
        browser.login().submit(receiver.customer());
        assertEquals(browser.dashboard().customer(), receiver.customer().name());
        var receiverUi = new BigDecimal(browser.account(to).balance());
        var credit = browser.history(to).transaction(reference, to).entry();

        var result = engine.reconcile(new Transfer(reference, from, to, senderBefore, receiverBefore, new BigDecimal("2000.15")),
                List.of(new Observation("UI", senderUi, receiverUi, List.of(debit, credit)),
                        new Observation("API", sender.api().account(from).balance(), receiver.api().account(to).balance(),
                                List.of(sender.api().entry(from, reference), receiver.api().entry(to, reference))),
                        new Observation("JDBC", database.balance(from), database.balance(to), database.entries(reference))));
        Reporter.getCurrentTestResult().setAttribute("reconciliation", result);
        assertTrue(result.passed(), result.failures());
    }

    @Test(description = "SB-INT-002 Controlled mismatch is detected without altering records", groups = "sanity")
    public void detectsMismatch() {
        String reference = "controlled-observation";
        var amount = new BigDecimal("2.00");
        var entries = List.of(new io.smartbank.automation.models.BankData.Entry(reference, 1, "DEBIT", amount, "COMPLETED"),
                new io.smartbank.automation.models.BankData.Entry(reference, 2, "CREDIT", amount, "COMPLETED"));
        var result = engine.reconcile(new Transfer(reference, 1, 2, new BigDecimal("10.00"), new BigDecimal("5.00"), amount),
                List.of(new Observation("UI", new BigDecimal("8.00"), new BigDecimal("7.00"), entries),
                        new Observation("API", new BigDecimal("8.00"), new BigDecimal("7.00"), entries),
                        new Observation("JDBC", new BigDecimal("8.01"), new BigDecimal("7.00"), entries)));
        Reporter.getCurrentTestResult().setAttribute("reconciliation", result);
        Reporter.getCurrentTestResult().setAttribute("controlledMismatch", true);
        assertFalse(result.passed(), "An altered observation must be detected");
        var failed = result.checks().stream().filter(check -> !check.passed()).toList();
        assertEquals(failed.size(), 2);
        assertEquals(failed.get(0).layer(), "JDBC");
        assertEquals(failed.get(0).rule(), "Sender balance");
        assertEquals(failed.get(0).difference(), "0.01");
        assertEquals(failed.get(1).rule(), "Combined balance");
    }
}
