package io.smartbank.automation.listeners;

import io.smartbank.automation.driver.DriverFactory;
import io.smartbank.automation.reports.ReportManager;
import io.smartbank.automation.utilities.Evidence;
import io.smartbank.automation.utilities.ScreenshotUtils;
import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.logging.LogType;
import org.testng.IInvokedMethod;
import org.testng.IInvokedMethodListener;
import org.testng.IReporter;
import org.testng.ISuite;
import org.testng.ITestResult;
import org.testng.xml.XmlSuite;

import java.util.List;

public final class ExecutionListener implements IInvokedMethodListener, IReporter {
    @Override
    public void afterInvocation(IInvokedMethod method, ITestResult result) {
        if (!method.isTestMethod()) return;
        var browser = DriverFactory.current();
        if (browser == null) return;
        if (browser instanceof HasCapabilities supplied) {
            var capabilities = supplied.getCapabilities();
            result.setAttribute("browser", capabilities.getBrowserName() + " " + capabilities.getBrowserVersion());
        }
        if (result.getThrowable() == null && result.getStatus() != ITestResult.FAILURE) return;
        try {
            result.setAttribute("screenshot", ScreenshotUtils.capture(browser));
        } catch (RuntimeException failure) {
            Evidence.log("layer=UI screenshot unavailable");
        }
        try {
            long errors = browser.manage().logs().get(LogType.BROWSER).getAll().stream()
                    .filter(entry -> entry.getLevel().intValue() >= java.util.logging.Level.SEVERE.intValue()).count();
            Evidence.log("layer=UI browser severe events=" + errors);
        } catch (RuntimeException failure) {
            Evidence.log("layer=UI browser logs unavailable");
        }
    }

    @Override
    public void generateReport(List<XmlSuite> xml, List<ISuite> suites, String outputDirectory) {
        ReportManager.generate(suites);
    }
}
