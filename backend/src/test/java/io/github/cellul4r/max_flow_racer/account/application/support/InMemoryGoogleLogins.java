package io.github.cellul4r.max_flow_racer.account.application.support;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.GoogleLoginGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AddedGoogleLogin;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;

/** Google logins without a database, for the accounts of a test. It keeps the gateway's promises. */
public final class InMemoryGoogleLogins implements GoogleLoginGateway {
    private final InMemoryAccounts accounts;
    private final Map<String, Long> accountIds = new HashMap<>();

    public InMemoryGoogleLogins(InMemoryAccounts accounts) {
        this.accounts = accounts;
    }

    @Override
    public Optional<Account> findByGoogleId(String googleId) {
        return Optional.ofNullable(accountIds.get(googleId)).flatMap(accounts::findById);
    }

    @Override
    public Optional<Account> createIfEmailFree(GoogleIdentity person, Instant now) {
        return accounts.createWithoutPassword(person.email(), now)
                .flatMap(account -> open(person, account.id()));
    }

    @Override
    public Optional<AddedGoogleLogin> addToAccount(GoogleIdentity person, Instant now) {
        Optional<Account> found = accounts.findAccountByEmail(person.email())
                .filter(account -> !accountIds.containsValue(account.id()));
        boolean removed = found.filter(account -> !account.emailConfirmed())
                .map(account -> accounts.removePassword(account.id())).orElse(false);
        return found.flatMap(account -> open(person, account.id()))
                .map(account -> new AddedGoogleLogin(account, removed));
    }

    private Optional<Account> open(GoogleIdentity person, long accountId) {
        accountIds.put(person.googleId(), accountId);
        accounts.confirmEmail(accountId);
        return accounts.findById(accountId);
    }
}
