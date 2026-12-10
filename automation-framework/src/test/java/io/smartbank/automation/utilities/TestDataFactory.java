package io.smartbank.automation.utilities;

import java.util.UUID;

public final class TestDataFactory {
    public record Customer(String name, String email, String password) {}

    private TestDataFactory() {}

    public static Customer customer() {
        return new Customer("Taylor Example", "customer-" + key() + "@example.test", key());
    }

    public static String key() { return UUID.randomUUID().toString(); }
}
