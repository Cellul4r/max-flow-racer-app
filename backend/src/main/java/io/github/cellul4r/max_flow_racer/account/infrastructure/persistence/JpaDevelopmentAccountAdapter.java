package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.DevelopmentAccountGateway;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;

/**
 * Creates the placeholder accounts of a development backend, in the same form
 * as the migrations V8 and V10 do. It stays apart from the adapter of the real
 * accounts, so it can go when the login pages exist.
 */
public class JpaDevelopmentAccountAdapter implements DevelopmentAccountGateway {
    private final AccountJpaRepository accounts;

    public JpaDevelopmentAccountAdapter(AccountJpaRepository accounts) {
        if (accounts == null) {
            throw new IllegalArgumentException("Account repository must not be null");
        }
        this.accounts = accounts;
    }

    @Override
    @Transactional
    public void createIfMissing(long accountId) {
        if (accounts.existsById(accountId)) {
            return;
        }
        accounts.continueAfter(accountId);
        accounts.insertPlaceholder(accountId, "owner-" + accountId + "@dev.invalid");
    }
}
