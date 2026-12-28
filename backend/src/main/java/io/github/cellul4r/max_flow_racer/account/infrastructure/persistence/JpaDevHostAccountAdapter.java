package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import java.time.Instant;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.DevHostAccountGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/**
 * Gives account 1 an email and password from {@code .env.dev} in the {@code dev}
 * profile, so existing host-1 games stay reachable once real logins replace the
 * temporary {@code X-Owner-Id} shortcut.
 */
public class JpaDevHostAccountAdapter implements DevHostAccountGateway {
    public static final long HOST_ONE_ID = 1L;

    private final AccountJpaRepository accounts;
    private final PasswordCredentialJpaRepository passwords;

    public JpaDevHostAccountAdapter(AccountJpaRepository accounts, PasswordCredentialJpaRepository passwords) {
        if (accounts == null || passwords == null) {
            throw new IllegalArgumentException("Account repositories must not be null");
        }
        this.accounts = accounts;
        this.passwords = passwords;
    }

    @Override
    @Transactional
    public void upsertHostOne(Email email, PasswordHash passwordHash, Instant now) {
        accounts.findByEmail(email.value())
                .filter(owner -> owner.getId() != HOST_ONE_ID)
                .ifPresent(owner -> {
                    throw new IllegalStateException("DEV_HOST_EMAIL already belongs to another account");
                });
        var existing = accounts.lockById(HOST_ONE_ID);
        if (existing.isPresent()) {
            var account = existing.get();
            account.correctEmail(email.value());
            account.confirmEmail(now);
        } else {
            accounts.continueAfter(HOST_ONE_ID);
            accounts.insertConfirmedAccount(HOST_ONE_ID, email.value(), now);
        }
        passwords.save(new PasswordCredentialEntity(HOST_ONE_ID, passwordHash.value()));
    }
}
