package io.smartbank;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(value = "/api", produces = "application/json")
public class BankApi {
    private final Bank bank;

    public BankApi(Bank bank) {
        this.bank = bank;
    }

    public record Registration(String name, String email, String password) {}
    public record Credentials(String email, String password) {}
    public record AccountRequest(String type) {}
    public record Deposit(BigDecimal amount, String key) {}
    public record Transfer(Long sender, Long receiver, BigDecimal amount, String key) {}

    @PostMapping(value = "/customers", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    Bank.Customer register(@RequestBody Registration body) {
        return bank.register(body.name(), body.email(), body.password());
    }

    @PostMapping(value = "/session", consumes = "application/json")
    Bank.Customer login(@RequestBody Credentials body, HttpServletRequest request) {
        Bank.Customer customer = bank.authenticate(body.email(), body.password());
        var previous = request.getSession(false);
        if (previous != null) previous.invalidate();
        request.getSession().setAttribute("customer", customer);
        return customer;
    }

    @GetMapping("/session")
    Bank.Customer session(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("customer") instanceof Bank.Customer customer)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue");
        }
        return customer;
    }

    @DeleteMapping("/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    @GetMapping("/accounts")
    List<Bank.Account> accounts(HttpServletRequest request) {
        return bank.accounts(session(request).id());
    }

    @PostMapping(value = "/accounts", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    Bank.Account create(@RequestBody AccountRequest body, HttpServletRequest request) {
        return bank.create(session(request).id(), body.type());
    }

    @GetMapping("/accounts/{id}")
    Bank.Account account(@PathVariable long id, HttpServletRequest request) {
        return bank.account(session(request).id(), id);
    }

    @PostMapping(value = "/accounts/{id}/deposits", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    Bank.Receipt deposit(@PathVariable long id, @RequestBody Deposit body, HttpServletRequest request) {
        return bank.move(session(request).id(), null, id, body.amount(), body.key());
    }

    @PostMapping(value = "/transfers", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    Bank.Receipt transfer(@RequestBody Transfer body, HttpServletRequest request) {
        long owner = session(request).id();
        if (body.sender() == null || body.receiver() == null) throw Bank.bad("Enter source and destination accounts");
        return bank.move(owner, body.sender(), body.receiver(), body.amount(), body.key());
    }

    @GetMapping("/accounts/{id}/transactions")
    List<Bank.Entry> history(@PathVariable long id, HttpServletRequest request) {
        return bank.history(session(request).id(), id);
    }

    @GetMapping("/accounts/{id}/transactions/{reference}")
    Bank.Entry detail(@PathVariable long id, @PathVariable String reference, HttpServletRequest request) {
        return bank.detail(session(request).id(), id, reference);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> businessError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid request payload"));
    }
}
