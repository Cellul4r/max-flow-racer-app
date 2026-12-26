package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/**
 * JPA implementation of the account gateways. The account and its password hash
 * are saved in one transaction, so there is never one without the other. The
 * database decides whether an email is free, in the same statement that saves
 * it, so two registrations at the same moment can't both succeed.
 *
 * <p>Not component-scanned: like every adapter in this project, it is
 * registered as a bean in its module's configuration.
 */
public class JpaAccountPersistenceAdapter implements AccountRepository {

    private final AccountJpaRepository accounts;
    private final PasswordCredentialJpaRepository passwords;

    public JpaAccountPersistenceAdapter(AccountJpaRepository accounts, PasswordCredentialJpaRepository passwords) {
        if (accounts == null || passwords == null) {
            throw new IllegalArgumentException("Repositories must not be null");
        }
        this.accounts = accounts;
        this.passwords = passwords;
    }

    @Override
    @Transactional
    public Optional<Account> createIfEmailFree(NewAccount account) {
        String email = account.email().value();
        if (accounts.insertIfEmailFree(email, account.createdAt()) == 0) {
            return Optional.empty();
        }
        Account saved = AccountEntityMapper.toDomain(accounts.findByEmail(email).orElseThrow());
        passwords.save(new PasswordCredentialEntity(saved.id(), account.passwordHash().value()));
        return Optional.of(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findById(long id) {
        return accounts.findById(id).map(AccountEntityMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PasswordLogin> findByEmail(Email email) {
        return accounts.findByEmail(email.value()).flatMap(account -> passwords.findById(account.getId())
                .map(password -> AccountEntityMapper.toPasswordLogin(account, password)));
    }
}
