package io.smartbank.automation.utilities;

import io.smartbank.automation.models.BankData.Entry;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class TransactionReconciliationEngine {
    public record Transfer(String reference, long sender, long receiver,
                           BigDecimal senderBefore, BigDecimal receiverBefore, BigDecimal amount) {}
    public record Observation(String layer, BigDecimal senderBalance, BigDecimal receiverBalance, List<Entry> entries) {}
    public record Check(String reference, String layer, String rule, String expected, String actual,
                        String difference, boolean passed, String reason) {}
    public record Result(String reference, List<Check> checks) {
        public boolean passed() { return checks.stream().allMatch(Check::passed); }
        public String failures() {
            return checks.stream().filter(check -> !check.passed()).map(check ->
                    check.layer() + " " + check.rule() + " expected " + check.expected() + ", observed " + check.actual())
                    .collect(java.util.stream.Collectors.joining("; "));
        }
    }

    public Result reconcile(Transfer transfer, List<Observation> observations) {
        List<Check> checks = new ArrayList<>();
        for (String layer : List.of("UI", "API", "JDBC")) {
            List<Observation> matches = observations.stream().filter(row -> row.layer().equals(layer)).toList();
            checks.add(numeric(transfer.reference(), layer, "Layer observations",
                    BigDecimal.ONE, BigDecimal.valueOf(matches.size())));
            if (matches.size() != 1) continue;
            Observation observation = matches.get(0);
            checks.add(numeric(transfer.reference(), layer, "Sender balance",
                    transfer.senderBefore().subtract(transfer.amount()), observation.senderBalance()));
            checks.add(numeric(transfer.reference(), layer, "Receiver balance",
                    transfer.receiverBefore().add(transfer.amount()), observation.receiverBalance()));
            checks.add(numeric(transfer.reference(), layer, "Combined balance",
                    transfer.senderBefore().add(transfer.receiverBefore()),
                    observation.senderBalance().add(observation.receiverBalance())));
            checks.add(numeric(transfer.reference(), layer, "Ledger entry count",
                    BigDecimal.valueOf(2), BigDecimal.valueOf(observation.entries().size())));
            verifyEntry(checks, transfer, observation, transfer.sender(), "DEBIT");
            verifyEntry(checks, transfer, observation, transfer.receiver(), "CREDIT");
        }
        return new Result(transfer.reference(), List.copyOf(checks));
    }

    private void verifyEntry(List<Check> checks, Transfer transfer, Observation observation, long account, String direction) {
        String ref = transfer.reference();
        String layer = observation.layer();
        List<Entry> entries = observation.entries().stream()
                .filter(entry -> entry.account() == account && direction.equals(entry.direction())).toList();
        checks.add(numeric(ref, layer, direction + " count", BigDecimal.ONE, BigDecimal.valueOf(entries.size())));
        if (entries.size() != 1) return;
        Entry entry = entries.get(0);
        checks.add(numeric(ref, layer, direction + " amount", transfer.amount(), entry.amount()));
        checks.add(compare(ref, layer, direction + " reference", ref, entry.reference(), ""));
        checks.add(compare(ref, layer, direction + " status", "COMPLETED", entry.status(), ""));
    }

    private Check numeric(String ref, String layer, String rule, BigDecimal expected, BigDecimal actual) {
        BigDecimal difference = actual.subtract(expected);
        boolean passed = difference.signum() == 0;
        return new Check(ref, layer, rule, expected.toPlainString(), actual.toPlainString(),
                difference.toPlainString(), passed, passed ? "" : rule + " differs from expected value");
    }

    private Check compare(String ref, String layer, String rule, String expected, String actual, String difference) {
        boolean passed = expected.equals(actual);
        return new Check(ref, layer, rule, expected, actual, difference, passed, passed ? "" : rule + " differs from expected value");
    }
}
