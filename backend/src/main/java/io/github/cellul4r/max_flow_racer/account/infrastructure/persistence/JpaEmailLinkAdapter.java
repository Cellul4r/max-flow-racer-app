package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose.CONFIRM_EMAIL;
import static io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose.NEW_PASSWORD;

import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.cellul4r.max_flow_racer.account.application.gateway.EmailLinkRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.EmailCorrection;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.EmailLinkEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.EmailLinkJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/**
 * JPA implementation of what the links in emails can do. Everything that makes
 * or uses a link locks the account first, so for one account these happen one
 * after the other: two requests at the same moment can't both use a link, or
 * both get the last one of the hour.
 *
 * <p>Not component-scanned: like every adapter in this project, it is
 * registered as a bean in its module's configuration.
 */
public class JpaEmailLinkAdapter implements EmailLinkRepository {
    private final AccountJpaRepository accounts;
    private final PasswordCredentialJpaRepository passwords;
    private final EmailLinkJpaRepository links;
    private final TransactionTemplate transaction;

    public JpaEmailLinkAdapter(AccountJpaRepository accounts, PasswordCredentialJpaRepository passwords,
            EmailLinkJpaRepository links, PlatformTransactionManager transactions) {
        if (accounts == null || passwords == null || links == null || transactions == null) {
            throw new IllegalArgumentException("Repositories and transactions must not be null");
        }
        this.accounts = accounts;
        this.passwords = passwords;
        this.links = links;
        this.transaction = new TransactionTemplate(transactions);
    }

    @Override
    @Transactional
    public boolean createIfAllowed(NewEmailLink link) {
        boolean sameEmail = accounts.lockById(link.accountId())
                .filter(account -> account.getEmail().equals(link.email().value())).isPresent();
        if (!sameEmail || tooMany(link)) {
            return false;
        }
        replaceOlder(link);
        return true;
    }

    @Override
    @Transactional
    public boolean confirmEmail(LinkTokenDigest link, Instant now) {
        Optional<AccountEntity> account = lockAccountOf(link, CONFIRM_EMAIL, now);
        account.ifPresent(owner -> owner.confirmEmail(now));
        return account.isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canChoosePassword(LinkTokenDigest link, Instant now) {
        return links.findAccountOfWorkingLink(link.value(), NEW_PASSWORD, now).isPresent();
    }

    @Override
    @Transactional
    public Optional<Account> choosePassword(LinkTokenDigest link, PasswordHash next, Instant now) {
        Optional<AccountEntity> found = lockAccountOf(link, NEW_PASSWORD, now);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        AccountEntity account = found.get();
        passwords.save(new PasswordCredentialEntity(account.getId(), next.value()));
        account.confirmEmail(now);
        links.endOpenLinks(account.getId());
        accounts.endLogins(Long.toString(account.getId()));
        return Optional.of(AccountEntityMapper.toDomain(account));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PasswordLogin> findByAccountId(long accountId) {
        return accounts.findById(accountId).flatMap(account -> passwords.findById(accountId)
                .map(password -> AccountEntityMapper.toPasswordLogin(account, password)));
    }

    /**
     * The transaction is inside, because the database can still refuse the
     * email when someone registers with it at the same moment.
     */
    @Override
    public EmailCorrection correctEmail(NewEmailLink link) {
        try {
            return transaction.execute(status -> correctIfPossible(link));
        } catch (DataIntegrityViolationException takenAtTheSameMoment) {
            return EmailCorrection.EMAIL_TAKEN;
        }
    }

    private EmailCorrection correctIfPossible(NewEmailLink link) {
        AccountEntity account = accounts.lockById(link.accountId()).orElseThrow();
        if (account.isEmailConfirmed()) {
            return EmailCorrection.ALREADY_CONFIRMED;
        }
        boolean taken = accounts.findByEmail(link.email().value())
                .filter(owner -> owner.getId() != account.getId()).isPresent();
        if (taken) {
            return EmailCorrection.EMAIL_TAKEN;
        }
        if (tooMany(link)) {
            return EmailCorrection.TOO_MANY_LINKS;
        }
        account.correctEmail(link.email().value());
        links.endOpenLinks(account.getId());
        replaceOlder(link);
        return EmailCorrection.CORRECTED;
    }

    /** Looks once more after waiting for the lock, because the link may have been used in the meantime. */
    private Optional<AccountEntity> lockAccountOf(LinkTokenDigest link, LinkPurpose purpose, Instant now) {
        Optional<AccountEntity> account =
                links.findAccountOfWorkingLink(link.value(), purpose, now).flatMap(accounts::lockById);
        boolean stillWorks = links.findAccountOfWorkingLink(link.value(), purpose, now).isPresent();
        return account.filter(locked -> stillWorks);
    }

    private boolean tooMany(NewEmailLink link) {
        return links.countByUserIdAndPurposeAndCreatedAtAfter(link.accountId(), link.purpose(), link.anHourBefore())
                >= NewEmailLink.MOST_PER_HOUR;
    }

    /** Rows older than an hour no longer count for the limit, so they are deleted here. */
    private void replaceOlder(NewEmailLink link) {
        links.deleteMadeUntil(link.accountId(), link.purpose(), link.anHourBefore());
        links.endOpenLink(link.accountId(), link.purpose());
        links.save(new EmailLinkEntity(link));
    }
}
