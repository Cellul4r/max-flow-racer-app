package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.GoogleLoginGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AddedGoogleLogin;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.GoogleLoginEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.EmailLinkJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.GoogleLoginJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/**
 * JPA implementation of the Google logins. Adding one locks the account first,
 * like everything that links in emails do, so of two at the same moment only
 * one is saved.
 *
 * <p>Not component-scanned: like every adapter in this project, it is
 * registered as a bean in its module's configuration.
 */
public class JpaGoogleLoginAdapter implements GoogleLoginGateway {
    private final AccountJpaRepository accounts;
    private final GoogleLoginJpaRepository googleLogins;
    private final PasswordCredentialJpaRepository passwords;
    private final EmailLinkJpaRepository links;

    public JpaGoogleLoginAdapter(AccountJpaRepository accounts, GoogleLoginJpaRepository googleLogins,
            PasswordCredentialJpaRepository passwords, EmailLinkJpaRepository links) {
        if (accounts == null || googleLogins == null || passwords == null || links == null) {
            throw new IllegalArgumentException("Repositories must not be null");
        }
        this.accounts = accounts;
        this.googleLogins = googleLogins;
        this.passwords = passwords;
        this.links = links;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findByGoogleId(String googleId) {
        return googleLogins.findByGoogleId(googleId)
                .flatMap(login -> accounts.findById(login.getUserId()))
                .map(AccountEntityMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<Account> createIfEmailFree(GoogleIdentity person, Instant now) {
        String email = person.email().value();
        if (accounts.insertIfEmailFree(email, now) == 0) {
            return Optional.empty();
        }
        return Optional.of(open(accounts.findByEmail(email).orElseThrow(), person, now));
    }

    @Override
    @Transactional
    public Optional<AddedGoogleLogin> addToAccount(GoogleIdentity person, Instant now) {
        Optional<AccountEntity> found = accounts.lockByEmail(person.email().value())
                .filter(account -> !googleLogins.existsById(account.getId()));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        AccountEntity account = found.get();
        boolean passwordRemoved = !account.isEmailConfirmed() && closeEveryOtherWayIn(account.getId());
        return Optional.of(new AddedGoogleLogin(open(account, person, now), passwordRemoved));
    }

    /** Returns whether there was a password. */
    private boolean closeEveryOtherWayIn(long accountId) {
        links.endOpenLinks(accountId);
        accounts.endLogins(Long.toString(accountId));
        return passwords.remove(accountId) == 1;
    }

    private Account open(AccountEntity account, GoogleIdentity person, Instant now) {
        googleLogins.save(new GoogleLoginEntity(account.getId(), person.googleId()));
        account.confirmEmail(now);
        return AccountEntityMapper.toDomain(account);
    }
}
