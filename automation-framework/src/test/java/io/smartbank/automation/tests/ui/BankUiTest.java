package io.smartbank.automation.tests.ui;

import io.smartbank.automation.base.BaseTest;
import io.smartbank.automation.pages.BankPages;
import io.smartbank.automation.utilities.TestDataFactory;
import org.testng.annotations.Test;

import java.util.function.ToLongFunction;

import static io.smartbank.automation.utilities.Evidence.money;
import static org.testng.Assert.*;

public class BankUiTest extends BaseTest {
    @Test(description = "SB-UI-001 Valid login", groups = "smoke")
    public void validLogin() {
        var profile = profile();
        var app = pages();
        app.login().submit(profile.customer());
        assertEquals(app.dashboard().customer(), profile.customer().name());
    }

    @Test(description = "SB-UI-002 Unregistered email")
    public void unknownEmail() {
        var login = pages().login();
        login.submit(TestDataFactory.customer());
        assertEquals(login.error(), "Invalid email or password");
    }

    @Test(description = "SB-UI-003 Incorrect password")
    public void wrongPassword() {
        var login = pages().login();
        login.submit(profile().customer().email(), "incorrect-password");
        assertEquals(login.error(), "Invalid email or password");
    }

    @Test(description = "SB-UI-004 Empty login credentials")
    public void emptyCredentials() {
        var login = pages().login();
        login.submit("", "");
        assertEquals(login.error(), "Enter email and password");
    }

    @Test(description = "SB-UI-005 Sign out invalidates entry to dashboard", groups = "smoke")
    public void signOut() {
        var app = signedIn(profile());
        app.logout().awaitSignIn();
        app.openDashboard();
        app.awaitSignInRedirect();
    }

    @Test(description = "SB-UI-006 Anonymous navigation to a protected account")
    public void protectedPage() {
        var app = pages();
        app.account(1);
        app.awaitSignInRedirect();
    }

    @Test(description = "SB-UI-007 Customer registration", groups = "smoke")
    public void registration() {
        var customer = TestDataFactory.customer();
        var app = pages();
        var register = app.registration();
        register.submit(customer);
        assertEquals(register.confirmation(), "Registration complete. You can sign in.");
        app.login().submit(customer);
        assertEquals(app.dashboard().customer(), customer.name());
    }

    @Test(description = "SB-UI-008 Duplicate email registration")
    public void duplicateEmail() {
        var register = pages().registration();
        register.submit(profile().customer());
        assertEquals(register.error(), "Email already registered");
    }

    @Test(description = "SB-UI-009 Registration requires a name")
    public void missingName() {
        var customer = TestDataFactory.customer();
        registrationError("", customer.email(), customer.password(), "Enter a customer name");
    }

    @Test(description = "SB-UI-010 Invalid customer email format")
    public void invalidEmail() {
        var customer = TestDataFactory.customer();
        registrationError(customer.name(), "invalid-email", customer.password(), "Enter a valid email address");
    }

    @Test(description = "SB-UI-011 Password below minimum length")
    public void shortPassword() {
        var customer = TestDataFactory.customer();
        registrationError(customer.name(), customer.email(), "short", "Password must contain at least 8 characters and at most 72 UTF-8 bytes");
    }

    @Test(description = "SB-UI-012 Create savings account", groups = "sanity")
    public void createSavings() {
        assertEquals(signedIn(profile()).openAccount().submit("SAVINGS").type(), "SAVINGS");
    }

    @Test(description = "SB-UI-013 Create current account")
    public void createCurrent() {
        assertEquals(signedIn(profile()).openAccount().submit("CURRENT").type(), "CURRENT");
    }

    @Test(description = "SB-UI-014 Account details display correct account number and type")
    public void accountDetails() {
        var profile = profile();
        long id = profile.api().create("CURRENT").id();
        var detail = signedIn(profile).account(id);
        assertEquals(detail.id(), id);
        assertEquals(detail.type(), "CURRENT");
    }

    @Test(description = "SB-UI-015 New account starts at zero")
    public void initialBalance() {
        var profile = profile();
        long id = profile.api().create("SAVINGS").id();
        money(signedIn(profile).account(id).balance(), "0.00");
    }

    @Test(description = "SB-UI-016 Account details show owner and deny another customer's account")
    public void accountOwnership() {
        var accounts = accounts("5.00");
        var app = signedIn(accounts.sender());
        assertEquals(app.account(accounts.from()).owner(), accounts.sender().customer().name());
        app.account(accounts.to());
        assertEquals(app.pageError(), "Account not found");
    }

    @Test(description = "SB-UI-017 Fund transfer updates sender balance", groups = "sanity")
    public void successfulTransfer() {
        var accounts = accounts("10.00");
        var app = signedIn(accounts.sender());
        complete(app, accounts, "3.00");
        money(app.account(accounts.from()).balance(), "7.00");
    }

    @Test(description = "SB-UI-018 Insufficient funds rejected")
    public void insufficientFunds() {
        rejectTransfer("10.01", Accounts::to, "Insufficient balance");
    }

    @Test(description = "SB-UI-019 Zero amount rejected")
    public void zeroTransfer() {
        rejectTransfer("0", Accounts::to, "Amount must be positive with at most two decimal places");
    }

    @Test(description = "SB-UI-020 Negative amount rejected")
    public void negativeTransfer() {
        rejectTransfer("-1", Accounts::to, "Amount must be positive with at most two decimal places");
    }

    @Test(description = "SB-UI-021 Unknown destination account rejected")
    public void unknownDestination() {
        rejectTransfer("1", accounts -> Long.MAX_VALUE, "Account not found");
    }

    @Test(description = "SB-UI-022 Transfer to source account rejected")
    public void sameAccount() {
        rejectTransfer("1", Accounts::from, "Choose different accounts");
    }

    @Test(description = "SB-UI-023 Transfer exactly the available balance")
    public void exactBalance() {
        var accounts = accounts("10.00");
        var app = signedIn(accounts.sender());
        complete(app, accounts, "10.00");
        money(app.account(accounts.from()).balance(), "0.00");
    }

    @Test(description = "SB-UI-024 Decimal transfer preserves cents")
    public void decimalTransfer() {
        var accounts = accounts("10.00");
        var app = signedIn(accounts.sender());
        complete(app, accounts, "1.23");
        money(app.account(accounts.from()).balance(), "8.77");
    }

    @Test(description = "SB-UI-025 Repeated submission does not debit twice")
    public void duplicateTransfer() {
        var accounts = accounts("10.00");
        var app = signedIn(accounts.sender());
        var transfer = app.transfer();
        transfer.submit(accounts.from(), accounts.to(), "2.00");
        assertTrue(transfer.confirmation().startsWith("COMPLETED"));
        transfer.resubmit();
        assertEquals(transfer.error(), "Duplicate transaction request");
        money(app.account(accounts.from()).balance(), "8.00");
    }

    @Test(description = "SB-UI-026 Transfer confirmation shows completed status and reference")
    public void confirmation() {
        var accounts = accounts("10.00");
        var transfer = signedIn(accounts.sender()).transfer();
        transfer.submit(accounts.from(), accounts.to(), "1.00");
        assertEquals(transfer.confirmation(), "COMPLETED · " + java.util.UUID.fromString(transfer.reference()));
    }

    @Test(description = "SB-UI-027 Debit history shows reference, amount, status and updated balance")
    public void debitHistory() {
        var accounts = accounts("10.00");
        var app = signedIn(accounts.sender());
        String reference = complete(app, accounts, "1.15");
        var debit = app.history(accounts.from()).transaction(reference, accounts.from()).entry();
        assertEquals(debit.reference(), reference);
        assertEquals(debit.direction(), "DEBIT");
        assertEquals(debit.status(), "COMPLETED");
        money(debit.amount().toPlainString(), "1.15");
        money(app.account(accounts.from()).balance(), "8.85");
    }

    @Test(description = "SB-UI-028 Deposit shows a completed credit and updated balance")
    public void creditHistory() {
        var profile = profile();
        long id = profile.api().create("SAVINGS").id();
        var app = signedIn(profile);
        var deposit = app.deposit(id);
        deposit.submit("3.50");
        String reference = deposit.confirmation().split(" · ")[1];
        var credit = app.history(id).transaction(reference, id).entry();
        assertEquals(credit.reference(), reference);
        assertEquals(credit.direction(), "CREDIT");
        assertEquals(credit.status(), "COMPLETED");
        money(credit.amount().toPlainString(), "3.50");
        money(app.account(id).balance(), "3.50");
    }

    private BankPages signedIn(Profile profile) {
        var app = pages();
        app.login().submit(profile.customer());
        assertEquals(app.dashboard().customer(), profile.customer().name());
        return app;
    }

    private void registrationError(String name, String email, String password, String message) {
        var registration = pages().registration();
        registration.submit(name, email, password);
        assertEquals(registration.error(), message);
    }

    private String complete(BankPages app, Accounts accounts, String amount) {
        var form = app.transfer();
        form.submit(accounts.from(), accounts.to(), amount);
        assertTrue(form.confirmation().startsWith("COMPLETED"));
        return form.reference();
    }

    private void rejectTransfer(String amount, ToLongFunction<Accounts> destination, String message) {
        var accounts = accounts("10.00");
        var app = signedIn(accounts.sender());
        var transfer = app.transfer();
        transfer.submit(accounts.from(), destination.applyAsLong(accounts), amount);
        assertEquals(transfer.error(), message);
        money(accounts.sender().api().account(accounts.from()).balance().toPlainString(), "10.00");
        money(accounts.receiver().api().account(accounts.to()).balance().toPlainString(), "5.00");
    }
}
