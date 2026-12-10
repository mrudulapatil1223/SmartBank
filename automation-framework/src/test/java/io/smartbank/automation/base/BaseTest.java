package io.smartbank.automation.base;

import io.smartbank.automation.driver.DriverFactory;
import io.smartbank.automation.pages.BankPages;
import io.smartbank.automation.utilities.ApiClient;
import io.smartbank.automation.utilities.TestDataFactory;
import io.smartbank.automation.utilities.TestDataFactory.Customer;
import org.testng.annotations.AfterMethod;

public abstract class BaseTest {
    public record Profile(Customer customer, long id, ApiClient api) {}
    public record Accounts(Profile sender, Profile receiver, long from, long to) {}

    protected Profile profile() {
        var person = TestDataFactory.customer();
        long id = ApiClient.expect(new ApiClient().register(person), 201).jsonPath().getLong("id");
        return new Profile(person, id, new ApiClient().authorized(person));
    }

    protected Accounts accounts(String balance) {
        var sender = profile();
        var receiver = profile();
        long from = sender.api().create("SAVINGS").id();
        long to = receiver.api().create("CURRENT").id();
        ApiClient.expect(sender.api().deposit(from, balance), 201);
        ApiClient.expect(receiver.api().deposit(to, "5.00"), 201);
        return new Accounts(sender, receiver, from, to);
    }

    protected BankPages pages() { return new BankPages(DriverFactory.get()); }

    @AfterMethod(alwaysRun = true)
    public void closeBrowser() {
        DriverFactory.close();
    }
}
