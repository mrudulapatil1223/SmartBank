package io.smartbank.automation.models;

import java.math.BigDecimal;

public final class BankData {
    public record Account(long id, BigDecimal balance) {}
    public record Entry(String reference, long account, String direction, BigDecimal amount, String status) {}

    private BankData() {}
}
