package io.smartbank.automation.config;

import java.time.Duration;
import java.util.Locale;

public final class ConfigurationReader {
    private ConfigurationReader() {}

    public static String url() { return setting("baseUrl", "BASE_URL", "http://127.0.0.1:8080"); }
    public static String browser() { return setting("browser", "BROWSER", "chrome").toLowerCase(Locale.ROOT); }
    public static String browserBinary() { return setting("browserBinary", "BROWSER_BINARY", ""); }
    public static boolean headless() { return Boolean.parseBoolean(setting("headless", "HEADLESS", "true")); }
    public static Duration timeout() { return Duration.ofSeconds(Long.parseLong(setting("waitSeconds", "WAIT_SECONDS", "12"))); }
    public static String dbUrl() { return setting("dbUrl", "DB_URL", "jdbc:mysql://127.0.0.1:3306/smartbank"); }
    public static String dbUser() { return setting("dbUser", "DB_USER", "smartbank"); }

    public static String dbPassword() {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("Set DB_PASSWORD for JDBC verification");
        return password;
    }

    private static String setting(String property, String variable, String fallback) {
        return System.getProperty(property, System.getenv().getOrDefault(variable, fallback));
    }
}
