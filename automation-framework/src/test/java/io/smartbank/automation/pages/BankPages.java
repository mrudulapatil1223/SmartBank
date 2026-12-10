package io.smartbank.automation.pages;

import io.smartbank.automation.config.ConfigurationReader;
import io.smartbank.automation.models.BankData.Entry;
import io.smartbank.automation.utilities.TestDataFactory.Customer;
import io.smartbank.automation.utilities.WaitUtils;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.Select;

import java.math.BigDecimal;

public final class BankPages {
    private final WebDriver browser;
    private final WaitUtils wait;

    public BankPages(WebDriver browser) {
        this.browser = browser;
        wait = new WaitUtils(browser);
    }

    public Login login() { open("login"); return new Login(); }
    public Registration registration() { open("register"); return new Registration(); }
    public Dashboard dashboard() { return new Dashboard(); }
    public Dashboard openDashboard() { open("dashboard"); return dashboard(); }
    public OpenAccount openAccount() { open("create"); return new OpenAccount(); }
    public AccountDetails account(long account) { open("account/" + account); return new AccountDetails(); }
    public Transfer transfer() { open("transfer"); return new Transfer(); }
    public Deposit deposit(long account) { open("deposit/" + account); return new Deposit(); }
    public History history(long account) { open("history/" + account); return new History(); }

    public void awaitSignInRedirect() {
        new org.openqa.selenium.support.ui.WebDriverWait(browser, ConfigurationReader.timeout())
                .until(org.openqa.selenium.support.ui.ExpectedConditions.urlContains("#login"));
        new Login().await();
    }

    public String pageError() { return wait.visible(By.cssSelector("main [role=alert]")).getText(); }

    public Logout logout() {
        wait.clickable(By.id("logout")).click();
        return new Logout();
    }

    private void open(String route) { browser.get(ConfigurationReader.url() + "/#" + route); }
    private String text(String id) { return wait.visible(By.id(id)).getText(); }
    private void enter(String name, String value) {
        var input = wait.visible(By.name(name));
        input.clear();
        if (!value.isEmpty()) input.sendKeys(value);
    }
    private void select(String name, String value) {
        new Select(wait.visible(By.name(name))).selectByValue(value);
    }
    private void submit() { wait.clickable(By.cssSelector("form button[type=submit]")).click(); }

    public abstract class Form {
        public String error() { return text("error"); }
        public String confirmation() { return text("confirmation"); }
    }

    public final class Login extends Form {
        public void submit(String email, String password) {
            enter("email", email);
            enter("password", password);
            BankPages.this.submit();
        }
        public void submit(Customer customer) { submit(customer.email(), customer.password()); }
        public void await() { wait.visible(By.name("password")); }
    }

    public final class Registration extends Form {
        public void submit(String name, String email, String password) {
            enter("name", name);
            enter("email", email);
            enter("password", password);
            BankPages.this.submit();
        }
        public void submit(Customer customer) { submit(customer.name(), customer.email(), customer.password()); }
    }

    public final class Dashboard {
        public String customer() { return text("customer"); }
    }

    public final class Logout {
        public void awaitSignIn() { new Login().await(); }
    }

    public final class OpenAccount extends Form {
        public AccountDetails submit(String type) {
            select("type", type);
            BankPages.this.submit();
            return new AccountDetails();
        }
    }

    public final class AccountDetails {
        public long id() { return Long.parseLong(text("account-id")); }
        public String owner() { return text("owner"); }
        public String type() { return text("account-type"); }
        public String balance() { return text("balance"); }
    }

    public final class Transfer extends Form {
        public void submit(long sender, long receiver, String amount) {
            select("sender", Long.toString(sender));
            enter("receiver", Long.toString(receiver));
            enter("amount", amount);
            BankPages.this.submit();
        }
        public void resubmit() { BankPages.this.submit(); }
        public String reference() { return wait.visible(By.id("confirmation")).getDomAttribute("data-reference"); }
    }

    public final class Deposit extends Form {
        public void submit(String amount) {
            enter("amount", amount);
            BankPages.this.submit();
        }
    }

    public final class History {
        public TransactionDetails transaction(String reference, long account) {
            wait.clickable(By.linkText(reference)).click();
            return new TransactionDetails(account);
        }
    }

    public final class TransactionDetails {
        private final long account;
        private TransactionDetails(long account) { this.account = account; }

        public Entry entry() {
            return new Entry(text("reference"), account, text("direction"),
                    new BigDecimal(text("amount")), text("status"));
        }
    }
}
