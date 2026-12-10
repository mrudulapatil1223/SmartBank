package io.smartbank.automation.tests.database;

import io.smartbank.automation.base.BaseTest;
import io.smartbank.automation.models.BankData.Entry;
import io.smartbank.automation.utilities.DatabaseUtils;
import io.smartbank.automation.utilities.TestDataFactory;
import org.testng.annotations.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static io.smartbank.automation.utilities.ApiClient.expect;
import static io.smartbank.automation.utilities.Evidence.money;
import static org.testng.Assert.*;

public class BankDatabaseTest extends BaseTest {
    private final DatabaseUtils database = new DatabaseUtils();

    @Test(description = "SB-DB-001 Customer and account persistence", groups = "sanity")
    public void customerAndAccount() {
        var profile = profile();
        long account = profile.api().create("SAVINGS").id();
        assertEquals(database.customerEmail(profile.id()), profile.customer().email());
        assertEquals(database.accountOwner(account), profile.id());
        money(database.balance(account).toPlainString(), "0.00");
    }

    @Test(description = "SB-DB-002 Ledger, reference uniqueness, and rollback")
    public void ledgerAndRollback() {
        var accounts = accounts("10.00");
        String key = TestDataFactory.key();
        var api = accounts.sender().api();
        String reference = expect(api.transfer(accounts.from(), accounts.to(), "2.25", key), 201).jsonPath().getString("reference");
        expect(api.transfer(accounts.from(), accounts.to(), "2.25", key), 409);
        String declined = TestDataFactory.key();
        expect(api.transfer(accounts.from(), accounts.to(), "10.00", declined), 422);
        assertEquals(database.transactionCount(reference), 1);
        assertEquals(database.requestCount(accounts.sender().id(), declined), 0, "Declined transfer should roll back");
        var entries = database.entries(reference);
        assertEquals(entries.size(), 2);
        assertEquals(entries.stream().map(Entry::direction).collect(Collectors.toSet()), Set.of("DEBIT", "CREDIT"));
        for (var row : entries) {
            assertEquals(row.status(), "COMPLETED");
            assertEquals(row.account(), row.direction().equals("DEBIT") ? accounts.from() : accounts.to());
            money(row.amount().toPlainString(), "2.25");
        }
        money(database.balance(accounts.from()).toPlainString(), "7.75");
        money(database.balance(accounts.to()).toPlainString(), "7.25");
    }
}
