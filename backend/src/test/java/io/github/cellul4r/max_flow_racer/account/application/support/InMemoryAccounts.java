package io.github.cellul4r.max_flow_racer.account.application.support;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateAccountGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;

/** Accounts without a database. It keeps the gateway's promise: a taken email saves nothing and answers empty. */
public final class InMemoryAccounts implements CreateAccountGateway {
    private final Map<String, String> hashesByEmail = new LinkedHashMap<>();

    @Override
    public Optional<Account> createIfEmailFree(NewAccount account) {
        String email = account.email().value();
        if (hashesByEmail.putIfAbsent(email, account.passwordHash().value()) != null) {
            return Optional.empty();
        }
        return Optional.of(new Account(hashesByEmail.size(), account.email(), account.createdAt()));
    }

    /** Every saved password hash, by email. */
    public Map<String, String> hashesByEmail() {
        return Map.copyOf(hashesByEmail);
    }
}
