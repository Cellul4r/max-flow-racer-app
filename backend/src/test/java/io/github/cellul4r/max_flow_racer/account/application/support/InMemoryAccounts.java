package io.github.cellul4r.max_flow_racer.account.application.support;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/**
 * Accounts without a database. It keeps the gateways' promises: a taken email
 * saves nothing and answers empty, and so does looking for an unknown one.
 */
public final class InMemoryAccounts implements AccountRepository {
    private final Map<Email, PasswordLogin> logins = new LinkedHashMap<>();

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

    /** Every saved password hash, by email. */
    public Map<String, String> hashesByEmail() {
        return logins.values().stream().collect(Collectors.toUnmodifiableMap(
                login -> login.account().email().value(), login -> login.passwordHash().value()));
    }
}
