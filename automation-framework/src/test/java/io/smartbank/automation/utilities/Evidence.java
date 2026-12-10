package io.smartbank.automation.utilities;

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.Reporter;

public final class Evidence {
    private static final Logger LOG = LoggerFactory.getLogger(Evidence.class);

    private Evidence() {}

    public static void log(String entry) {
        LOG.info("{}", entry);
        Reporter.log(entry);
    }

    public static void money(String actual, String expected) {
        Assert.assertEquals(new BigDecimal(actual).compareTo(new BigDecimal(expected)), 0,
                "Money expected " + expected + " but observed " + actual);
    }
}
