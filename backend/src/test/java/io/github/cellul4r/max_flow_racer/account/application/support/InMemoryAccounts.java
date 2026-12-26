package io.github.cellul4r.max_flow_racer.account.application.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/**
 * Accounts without a database. It keeps the gateways' promises: a taken email
 * saves nothing and answers empty, and so does looking for an unknown one.
 */
public final class InMemoryAccounts implements AccountRepository {
    private final Map<Email, PasswordLogin> logins = new LinkedHashMap<>();
    private final List<Long> loginsEnded = new ArrayList<>();

    @Override
    public Optional<Account> createIfEmailFree(NewAccount account) {
        if (logins.containsKey(account.email())) {
            return Optional.empty();
        }
        Account saved = new Account(logins.size() + 1, account.email(), account.createdAt());
        logins.put(saved.email(), new PasswordLogin(saved, account.passwordHash()));
        return Optional.of(saved);
    }

    @Override
    public Optional<Account> findById(long id) {
        return logins.values().stream().map(PasswordLogin::account).filter(account -> account.id() == id).findFirst();
    }

    @Override
    public Optional<PasswordLogin> findByEmail(Email email) {
        return Optional.ofNullable(logins.get(email));
    }

    @Override
    public Optional<PasswordLogin> findByAccountId(long accountId) {
        return findById(accountId).map(account -> logins.get(account.email()));
    }

    @Override
    public boolean changeAndEndLogins(long accountId, PasswordHash current, PasswordHash next) {
        Optional<PasswordLogin> saved = findByAccountId(accountId)
                .filter(login -> login.passwordHash().equals(current));
        saved.ifPresent(login -> {
            logins.put(login.account().email(), new PasswordLogin(login.account(), next));
            loginsEnded.add(accountId);
        });
        return saved.isPresent();
    }

    /** The accounts whose logins were ended, in order. */
    public List<Long> loginsEnded() {
        return List.copyOf(loginsEnded);
    }

    /** Every saved password hash, by email. */
    public Map<String, String> hashesByEmail() {
        return logins.values().stream().collect(Collectors.toUnmodifiableMap(
                login -> login.account().email().value(), login -> login.passwordHash().value()));
    }
}
