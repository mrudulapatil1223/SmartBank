package io.smartbank.automation.tests.api;

import io.smartbank.automation.base.BaseTest;
import io.smartbank.automation.utilities.ApiClient;
import io.smartbank.automation.utilities.TestDataFactory;
import org.testng.annotations.Test;

import java.util.Map;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static io.smartbank.automation.utilities.ApiClient.expect;
import static io.smartbank.automation.utilities.Evidence.money;
import static org.testng.Assert.*;

public class BankApiTest extends BaseTest {
    @Test(description = "SB-API-001 Customer creation and authenticated session", groups = {"smoke", "sanity"})
    public void customerAndSession() {
        var person = TestDataFactory.customer();
        var client = new ApiClient();
        var created = expect(client.register(person), 201);
        created.then().body(matchesJsonSchemaInClasspath("schemas/customer.json"));
        assertEquals(created.jsonPath().getString("email"), person.email());
        var login = expect(client.login(person.email(), person.password()), 200);
        assertTrue(login.getHeader("Set-Cookie").contains("HttpOnly"), "Session cookie must be HttpOnly");
        var authenticated = client.authorized(person);
        expect(authenticated.send("DELETE", "/session", null), 204);
        expect(authenticated.send("GET", "/session", null), 401);
    }

    @Test(description = "SB-API-002 Account creation and retrieval", groups = "sanity")
    public void createAndReadAccount() {
        var profile = profile();
        var created = profile.api().create("CURRENT");
        var account = expect(profile.api().send("GET", "/accounts/" + created.id(), null), 200);
        account.then().body(matchesJsonSchemaInClasspath("schemas/account.json"));
        assertEquals(account.jsonPath().getLong("id"), created.id());
        assertEquals(account.jsonPath().getString("type"), "CURRENT");
        money(account.jsonPath().getString("balance"), "0.00");
    }

    @Test(description = "SB-API-003 Transfer receipt and transaction history", groups = "sanity")
    public void transferAndHistory() {
        var accounts = accounts("10.00");
        var result = expect(accounts.sender().api().transfer(accounts.from(), accounts.to(), "2.50", TestDataFactory.key()), 201);
        result.then().body(matchesJsonSchemaInClasspath("schemas/receipt.json"));
        String reference = result.jsonPath().getString("reference");
        var history = expect(accounts.receiver().api().send("GET", "/accounts/" + accounts.to() + "/transactions", null), 200);
        assertTrue(history.jsonPath().getList("reference").contains(reference), "Receiver history must include the transfer");
        var credit = accounts.receiver().api().entry(accounts.to(), reference);
        assertEquals(credit.direction(), "CREDIT");
        money(credit.amount().toPlainString(), "2.50");
    }

    @Test(description = "SB-API-004 Invalid authentication and missing session")
    public void invalidAuthentication() {
        var client = new ApiClient();
        var response = expect(client.login("missing@example.test", "incorrect"), 401);
        assertEquals(response.jsonPath().getString("message"), "Invalid email or password");
        expect(client.send("GET", "/accounts", null), 401);
    }

    @Test(description = "SB-API-005 Malformed and incomplete transfer payloads")
    public void invalidPayload() {
        var client = profile().api();
        assertEquals(expect(client.send("POST", "/transfers", "{"), 400).jsonPath().getString("message"),
                "Invalid request payload");
        assertEquals(expect(client.send("POST", "/transfers", Map.of("sender", 1)), 400).jsonPath().getString("message"),
                "Enter source and destination accounts");
    }

    @Test(description = "SB-API-006 Unknown account")
    public void invalidAccount() {
        var response = expect(profile().api().send("GET", "/accounts/" + Long.MAX_VALUE, null), 404);
        assertEquals(response.jsonPath().getString("message"), "Account not found");
    }

    @Test(description = "SB-API-007 Insufficient funds preserve both account balances")
    public void insufficientFunds() {
        var accounts = accounts("1.00");
        var response = expect(accounts.sender().api().transfer(accounts.from(), accounts.to(), "1.01", TestDataFactory.key()), 422);
        assertEquals(response.jsonPath().getString("message"), "Insufficient balance");
        money(accounts.sender().api().account(accounts.from()).balance().toPlainString(), "1.00");
        money(accounts.receiver().api().account(accounts.to()).balance().toPlainString(), "5.00");
    }

    @Test(description = "SB-API-008 Another customer cannot read or debit an account")
    public void ownership() {
        var accounts = accounts("9.00");
        var client = accounts.receiver().api();
        expect(client.send("GET", "/accounts/" + accounts.from(), null), 404);
        expect(client.send("GET", "/accounts/" + accounts.from() + "/transactions", null), 404);
        expect(client.transfer(accounts.from(), accounts.to(), "1.00", TestDataFactory.key()), 404);
        money(accounts.sender().api().account(accounts.from()).balance().toPlainString(), "9.00");
    }
}
