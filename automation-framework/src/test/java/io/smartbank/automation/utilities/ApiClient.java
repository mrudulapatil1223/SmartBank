package io.smartbank.automation.utilities;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import io.restassured.specification.ResponseSpecification;
import io.smartbank.automation.config.ConfigurationReader;
import io.smartbank.automation.models.BankData.Account;
import io.smartbank.automation.models.BankData.Entry;
import io.smartbank.automation.utilities.TestDataFactory.Customer;

import java.math.BigDecimal;
import java.util.Map;

public final class ApiClient {
    private final String session;
    private final RequestSpecification specification = new RequestSpecBuilder()
            .setBaseUri(ConfigurationReader.url()).setBasePath("/api")
            .setContentType(ContentType.JSON).setAccept(ContentType.JSON)
            .setConfig(io.restassured.config.RestAssuredConfig.config().httpClient(
                    io.restassured.config.HttpClientConfig.httpClientConfig()
                            .setParam("http.connection.timeout", 10000).setParam("http.socket.timeout", 10000)))
            .build();
    private static final ResponseSpecification JSON = new ResponseSpecBuilder().expectContentType(ContentType.JSON).build();

    public ApiClient() { this(null); }
    private ApiClient(String session) { this.session = session; }

    public Response register(Customer customer) {
        return send("POST", "/customers", Map.of("name", customer.name(), "email", customer.email(), "password", customer.password()));
    }

    public Response login(String email, String password) {
        return send("POST", "/session", Map.of("email", email, "password", password));
    }

    public ApiClient authorized(Customer customer) {
        Response response = expect(login(customer.email(), customer.password()), 200);
        String cookie = response.getCookie("JSESSIONID");
        if (cookie == null) throw new AssertionError("Login response did not set the session cookie");
        return new ApiClient(cookie);
    }

    public Account create(String type) {
        return account(expect(send("POST", "/accounts", Map.of("type", type)), 201));
    }

    public Account account(long id) {
        return account(expect(send("GET", "/accounts/" + id, null), 200));
    }

    public Entry entry(long account, String reference) {
        var json = expect(send("GET", "/accounts/" + account + "/transactions/" + reference, null), 200).jsonPath();
        return new Entry(json.getString("reference"), json.getLong("accountId"), json.getString("direction"),
                new BigDecimal(json.getString("amount")), json.getString("status"));
    }

    public Response deposit(long id, String amount) {
        return send("POST", "/accounts/" + id + "/deposits", Map.of("amount", amount, "key", TestDataFactory.key()));
    }

    public Response transfer(long from, long to, String amount, String key) {
        return send("POST", "/transfers", Map.of("sender", from, "receiver", to, "amount", amount, "key", key));
    }

    public Response send(String method, String path, Object body) {
        var request = io.restassured.RestAssured.given().spec(specification);
        if (session != null) request.cookie("JSESSIONID", session);
        if (body != null) request.body(body);
        Response response = request.request(method, path);
        Evidence.log("layer=API method=" + method + " path=" + path + " status=" + response.statusCode()
                + " ms=" + response.time());
        return response;
    }

    public static Response expect(Response response, int status) {
        var validation = response.then().statusCode(status);
        if (status != 204) validation.spec(JSON);
        return response;
    }

    private static Account account(Response response) {
        return new Account(response.jsonPath().getLong("id"), new BigDecimal(response.jsonPath().getString("balance")));
    }
}
