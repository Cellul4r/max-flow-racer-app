package io.github.cellul4r.max_flow_racer.account.application.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/**
 * Accounts without a database, with a password or without one. It keeps the
 * gateways' promises: a taken email saves nothing and answers empty, and so
 * does looking for an unknown one.
 */
public final class InMemoryAccounts implements AccountRepository {
    private final Map<Long, Account> accounts = new LinkedHashMap<>();
    private final Map<Long, PasswordHash> passwords = new LinkedHashMap<>();
    private final List<Long> loginsEnded = new ArrayList<>();

    @Override
    public Optional<Account> createIfEmailFree(NewAccount account) {
        Optional<Account> saved = createWithoutPassword(account.email(), account.createdAt());
        saved.ifPresent(created -> passwords.put(created.id(), account.passwordHash()));
        return saved;
    }

    /** What only Google can do, for {@link InMemoryGoogleLogins}. */
    Optional<Account> createWithoutPassword(Email email, Instant now) {
        if (findAccountByEmail(email).isPresent()) {
            return Optional.empty();
        }
        Account saved = new Account(accounts.size() + 1, email, now, false);
        accounts.put(saved.id(), saved);
        return Optional.of(saved);
    }

    @Override
    public Optional<Account> findById(long id) {
        return Optional.ofNullable(accounts.get(id));
    }

    @Override
    public Optional<AccountDetails> findDetails(long accountId) {
        return findById(accountId).map(account -> new AccountDetails(account, passwords.containsKey(accountId)));
    }

    @Override
    public Optional<PasswordLogin> findByEmail(Email email) {
        return findAccountByEmail(email).flatMap(account -> findByAccountId(account.id()));
    }

    @Override
    public Optional<PasswordLogin> findByAccountId(long accountId) {
        return Optional.ofNullable(passwords.get(accountId))
                .map(password -> new PasswordLogin(accounts.get(accountId), password));
    }

    @Override
    public boolean changeAndEndLogins(long accountId, PasswordHash current, PasswordHash next) {
        if (!current.equals(passwords.get(accountId))) {
            return false;
        }
        choosePassword(accountId, next);
        return true;
    }

    /** What only a link can change, for {@link InMemoryEmailLinks}. */
    void choosePassword(long accountId, PasswordHash next) {
        passwords.put(accountId, next);
        loginsEnded.add(accountId);
    }

    boolean removePassword(long accountId) {
        loginsEnded.add(accountId);
        return passwords.remove(accountId) != null;
    }

    void confirmEmail(long accountId) {
        Account account = accounts.get(accountId);
        accounts.put(accountId, new Account(accountId, account.email(), account.createdAt(), true));
    }

    public void confirmEmailOf(Account account) {
        confirmEmail(account.id());
    }

    void correctEmail(long accountId, Email email) {
        accounts.put(accountId, new Account(accountId, email, accounts.get(accountId).createdAt(), false));
    }

    @Override
    public Optional<Account> findAccountByEmail(Email email) {
        return accounts.values().stream().filter(account -> account.email().equals(email)).findFirst();
    }

    /** The accounts whose logins were ended, in order. */
    public List<Long> loginsEnded() {
        return List.copyOf(loginsEnded);
    }

    /** Every saved password hash, by email. */
    public Map<String, String> hashesByEmail() {
        return passwords.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                password -> accounts.get(password.getKey()).email().value(), password -> password.getValue().value()));
    }
}
