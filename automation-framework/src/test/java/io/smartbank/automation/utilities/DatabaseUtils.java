package io.smartbank.automation.utilities;

import io.smartbank.automation.config.ConfigurationReader;
import io.smartbank.automation.models.BankData.Entry;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class DatabaseUtils {
    @FunctionalInterface
    private interface Mapper<T> { T map(ResultSet row) throws SQLException; }

    public String customerEmail(long id) {
        return single(query("customer by ID", "SELECT email FROM customers WHERE id=?", row -> row.getString(1), id));
    }

    public long accountOwner(long id) {
        return single(query("account owner", "SELECT customer_id FROM accounts WHERE id=?", row -> row.getLong(1), id));
    }

    public BigDecimal balance(long id) {
        return single(query("account balance", "SELECT balance FROM accounts WHERE id=?", row -> row.getBigDecimal(1), id));
    }

    public int transactionCount(String reference) {
        return single(query("transaction reference count", "SELECT COUNT(*) FROM bank_transactions WHERE reference=?",
                row -> row.getInt(1), reference));
    }

    public int requestCount(long customer, String key) {
        return single(query("transaction request count", "SELECT COUNT(*) FROM bank_transactions WHERE customer_id=? AND request_key=?",
                row -> row.getInt(1), customer, key));
    }

    public List<Entry> entries(String reference) {
        return query("ledger entries by reference", """
            SELECT e.reference,e.account_id,e.direction,e.amount,t.status
            FROM ledger_entries e JOIN bank_transactions t ON e.reference=t.reference WHERE e.reference=?
            """, row -> new Entry(row.getString(1), row.getLong(2), row.getString(3), row.getBigDecimal(4),
                    row.getString(5)), reference);
    }

    private <T> T single(List<T> rows) {
        if (rows.size() != 1) throw new AssertionError("Expected one database row, found " + rows.size());
        return rows.get(0);
    }

    private <T> List<T> query(String description, String sql, Mapper<T> mapper, Object... parameters) {
        try (Connection connection = DriverManager.getConnection(ConfigurationReader.dbUrl(),
                ConfigurationReader.dbUser(), ConfigurationReader.dbPassword())) {
            connection.setReadOnly(true);
            try (var statement = connection.prepareStatement(sql)) {
                statement.setQueryTimeout(10);
                for (int i = 0; i < parameters.length; i++) statement.setObject(i + 1, parameters[i]);
                try (var result = statement.executeQuery()) {
                    List<T> rows = new ArrayList<>();
                    while (result.next()) rows.add(mapper.map(result));
                    Evidence.log("layer=JDBC query=" + description + " rows=" + rows.size());
                    return rows;
                }
            }
        } catch (SQLException error) {
            throw new IllegalStateException("JDBC query failed (" + description + "), SQL state " + error.getSQLState());
        }
    }
}
