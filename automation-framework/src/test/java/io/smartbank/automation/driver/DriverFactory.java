package io.smartbank.automation.driver;

import io.smartbank.automation.config.ConfigurationReader;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.logging.LogType;
import org.openqa.selenium.logging.LoggingPreferences;
import java.util.logging.Level;

public final class DriverFactory {
    private static final ThreadLocal<WebDriver> DRIVERS = new ThreadLocal<>();

    private DriverFactory() {}

    public static WebDriver get() {
        if (DRIVERS.get() == null) {
            WebDriver browser = create();
            DRIVERS.set(browser);
            browser.manage().window().setSize(new org.openqa.selenium.Dimension(1360, 960));
        }
        return DRIVERS.get();
    }

    private static WebDriver create() {
        boolean headless = ConfigurationReader.headless();
        String binary = ConfigurationReader.browserBinary();
        return switch (ConfigurationReader.browser()) {
            case "chrome" -> {
                var options = new ChromeOptions();
                if (!binary.isBlank()) options.setBinary(binary);
                options.setCapability("goog:loggingPrefs", logging());
                if (headless) options.addArguments("--headless=new");
                yield new ChromeDriver(options);
            }
            case "firefox" -> {
                var options = new FirefoxOptions();
                if (!binary.isBlank()) options.setBinary(binary);
                if (headless) options.addArguments("-headless");
                yield new FirefoxDriver(options);
            }
            case "edge" -> {
                var options = new EdgeOptions();
                if (!binary.isBlank()) options.setBinary(binary);
                options.setCapability("ms:loggingPrefs", logging());
                if (headless) options.addArguments("--headless=new");
                yield new EdgeDriver(options);
            }
            default -> throw new IllegalArgumentException("Use chrome, firefox, or edge");
        };
    }

    private static LoggingPreferences logging() {
        var preferences = new LoggingPreferences();
        preferences.enable(LogType.BROWSER, Level.SEVERE);
        return preferences;
    }

    public static WebDriver current() { return DRIVERS.get(); }

    public static void close() {
        WebDriver driver = DRIVERS.get();
        try {
            if (driver != null) driver.quit();
        } finally {
            DRIVERS.remove();
        }
    }
}
