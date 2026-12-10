package io.smartbank;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Bank {
    public record Customer(long id, String name, String email) {}
    public record Account(long id, String type, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance) {}
    public record Entry(String reference, long accountId, String direction, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String status, String createdAt) {}
    public record Receipt(String reference, String status, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount) {}

    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");
    private static final String ENTRIES = """
        SELECT e.reference, e.account_id, e.direction, e.amount, t.status, t.created_at
        FROM ledger_entries e JOIN bank_transactions t ON t.reference = e.reference
        """;
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    public Bank(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Customer register(String name, String email, String password) {
        if (name == null || name.isBlank() || name.length() > 100) throw bad("Enter a customer name");
        if (email == null || email.length() > 254 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw bad("Enter a valid email address");
        }
        if (password == null || password.length() < 8 ||
                password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw bad("Password must contain at least 8 characters and at most 72 UTF-8 bytes");
        }
        String normalized = email.toLowerCase(Locale.ROOT);
        try {
            long id = insert("INSERT INTO customers(name,email,password_hash) VALUES(?,?,?)",
                    name.strip(), normalized, passwords.encode(password));
            return new Customer(id, name.strip(), normalized);
        } catch (DuplicateKeyException ignored) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
    }

    public Customer authenticate(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) throw bad("Enter email and password");
        return jdbc.query("SELECT * FROM customers WHERE email = ?", (rs, row) ->
                new LoginRow(new Customer(rs.getLong("id"), rs.getString("name"), rs.getString("email")),
                        rs.getString("password_hash")), email).stream()
                .filter(row -> password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
                        && passwords.matches(password, row.hash()))
                .map(LoginRow::customer).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
    }

    private record LoginRow(Customer customer, String hash) {}

    @Transactional
    public void seed(String name, String email, String password) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM customers WHERE email=?", Integer.class, email) == 0) {
            Customer customer = register(name, email, password);
            Account account = create(customer.id(), "SAVINGS");
            move(customer.id(), null, account.id(), new BigDecimal("10000.00"), "seed-deposit");
        }
    }

    public Account create(long owner, String type) {
        if (!List.of("SAVINGS", "CURRENT").contains(type == null ? "" : type)) throw bad("Select SAVINGS or CURRENT");
        long id = insert("INSERT INTO accounts(customer_id,type) VALUES(?,?)", owner, type);
        return account(owner, id);
    }

    public List<Account> accounts(long owner) {
        return jdbc.query("SELECT * FROM accounts WHERE customer_id=? ORDER BY id",
                (rs, row) -> new Account(rs.getLong("id"), rs.getString("type"), rs.getBigDecimal("balance")), owner);
    }

    public Account account(long owner, long id) {
        return jdbc.query("SELECT * FROM accounts WHERE id=? AND customer_id=?",
                (rs, row) -> new Account(rs.getLong("id"), rs.getString("type"), rs.getBigDecimal("balance")), id, owner)
                .stream().findFirst().orElseThrow(() -> missing("Account not found"));
    }

    public List<Entry> history(long owner, long id) {
        account(owner, id);
        return entries(ENTRIES + " WHERE e.account_id=? ORDER BY t.created_at DESC, e.reference", id);
    }

    public Entry detail(long owner, long id, String reference) {
        account(owner, id);
        return entries(ENTRIES + " WHERE e.account_id=? AND e.reference=?", id, reference)
                .stream().findFirst().orElseThrow(() -> missing("Transaction not found"));
    }

    private List<Entry> entries(String sql, Object... args) {
        return jdbc.query(sql, (rs, row) -> new Entry(rs.getString(1), rs.getLong(2), rs.getString(3),
                rs.getBigDecimal(4), rs.getString(5), rs.getTimestamp(6).toInstant().toString()), args);
    }

    @Transactional
    public Receipt move(long owner, Long sender, long receiver, BigDecimal input, String key) {
        BigDecimal amount = money(input);
        if (key == null || !key.matches("[a-zA-Z0-9_-]{1,64}")) throw bad("Provide a valid request key");
        if (sender != null && sender == receiver) throw bad("Choose different accounts");

        // Acquire account row locks in ascending order for every transfer.
        long first = sender == null ? receiver : Math.min(sender, receiver);
        long last = sender == null ? receiver : Math.max(sender, receiver);
        LockedAccount firstRow = lock(first);
        LockedAccount lastRow = first == last ? firstRow : lock(last);
        LockedAccount destination = receiver == first ? firstRow : lastRow;
        LockedAccount source = sender == null ? null : (sender == first ? firstRow : lastRow);
        if ((source == null ? destination.owner() : source.owner()) != owner) throw missing("Account not found");

        String reference = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                INSERT INTO bank_transactions(reference,customer_id,request_key,sender_id,receiver_id,amount,status)
                VALUES(?,?,?,?,?,?, 'COMPLETED')
                """, reference, owner, key, sender, receiver, amount);
        } catch (DuplicateKeyException ignored) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Duplicate transaction request");
        }
        if (source != null && source.balance().compareTo(amount) < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient balance");
        }
        if (destination.balance().add(amount).compareTo(MAX_BALANCE) > 0) throw bad("Destination balance exceeds limit");
        if (source != null) post(reference, sender, amount, "DEBIT", amount.negate());
        post(reference, receiver, amount, "CREDIT", amount);
        return new Receipt(reference, "COMPLETED", amount);
    }

    private record LockedAccount(long owner, BigDecimal balance) {}

    private LockedAccount lock(long id) {
        return jdbc.query("SELECT customer_id,balance FROM accounts WHERE id=? FOR UPDATE",
                (rs, row) -> new LockedAccount(rs.getLong(1), rs.getBigDecimal(2)), id)
                .stream().findFirst().orElseThrow(() -> missing("Account not found"));
    }

    private void post(String reference, long account, BigDecimal amount, String direction, BigDecimal delta) {
        jdbc.update("UPDATE accounts SET balance=balance+? WHERE id=?", delta, account);
        jdbc.update("INSERT INTO ledger_entries(reference,account_id,direction,amount) VALUES(?,?,?,?)",
                reference, account, direction, amount);
    }

    private long insert(String sql, Object... values) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            return statement;
        }, keys);
        return java.util.Objects.requireNonNull(keys.getKey()).longValue();
    }

    private static BigDecimal money(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.compareTo(MAX_BALANCE) > 0) {
            throw bad("Amount must be positive with at most two decimal places");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException missing(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
