package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.EmailLinkJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/**
 * JPA implementation of the account gateways. The account and its password hash
 * are saved in one transaction, so there is never one without the other. The
 * database decides whether an email is free, in the same statement that saves
 * it, so two registrations at the same moment can't both succeed. In the same
 * way a changed password and the end of the account's logins and links are saved
 * together.
 *
 * <p>Not component-scanned: like every adapter in this project, it is
 * registered as a bean in its module's configuration.
 */
public class JpaAccountPersistenceAdapter implements AccountRepository {

    private final AccountJpaRepository accounts;
    private final PasswordCredentialJpaRepository passwords;
    private final EmailLinkJpaRepository links;

    public JpaAccountPersistenceAdapter(AccountJpaRepository accounts, PasswordCredentialJpaRepository passwords,
            EmailLinkJpaRepository links) {
        if (accounts == null || passwords == null || links == null) {
            throw new IllegalArgumentException("Repositories must not be null");
        }
        this.accounts = accounts;
        this.passwords = passwords;
        this.links = links;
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
    public Optional<AccountDetails> findDetails(long accountId) {
        return accounts.findById(accountId).map(AccountEntityMapper::toDomain)
                .map(account -> new AccountDetails(account, passwords.existsById(accountId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findAccountByEmail(Email email) {
        return accounts.findByEmail(email.value()).map(AccountEntityMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PasswordLogin> findByEmail(Email email) {
        return accounts.findByEmail(email.value()).flatMap(this::withPassword);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PasswordLogin> findByAccountId(long accountId) {
        return accounts.findById(accountId).flatMap(this::withPassword);
    }

    @Override
    @Transactional
    public boolean changeAndEndLogins(long accountId, PasswordHash current, PasswordHash next) {
        if (passwords.replaceHash(accountId, current.value(), next.value()) == 0) {
            return false;
        }
        accounts.endLogins(Long.toString(accountId));
        links.endOpenLinks(accountId);
        return true;
    }

    /** Empty when the account has no password. */
    private Optional<PasswordLogin> withPassword(AccountEntity account) {
        return passwords.findById(account.getId())
                .map(password -> AccountEntityMapper.toPasswordLogin(account, password));
    }
}
