package io.github.cellul4r.max_flow_racer.account.application.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.gateway.EmailLinkRepository;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.EmailCorrection;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/** Links without a database, for the accounts of a test. It keeps the gateways' promises. */
public final class InMemoryEmailLinks implements EmailLinkRepository {
    private final InMemoryAccounts accounts;
    private final List<NewEmailLink> created = new ArrayList<>();
    private final List<NewEmailLink> open = new ArrayList<>();

    public InMemoryEmailLinks(InMemoryAccounts accounts) {
        this.accounts = accounts;
    }

    @Override
    public boolean createIfAllowed(NewEmailLink link) {
        boolean sameEmail = accounts.findById(link.accountId())
                .filter(account -> account.email().equals(link.email())).isPresent();
        if (!sameEmail || tooMany(link)) {
            return false;
        }
        open.removeIf(older -> older.accountId() == link.accountId() && older.purpose() == link.purpose());
        created.add(link);
        open.add(link);
        return true;
    }

    @Override
    public boolean confirmEmail(LinkTokenDigest link, Instant now) {
        Optional<NewEmailLink> working = working(link, LinkPurpose.CONFIRM_EMAIL, now);
        working.ifPresent(found -> accounts.confirmEmail(found.accountId()));
        return working.isPresent();
    }

    @Override
    public boolean canChoosePassword(LinkTokenDigest link, Instant now) {
        return working(link, LinkPurpose.NEW_PASSWORD, now).isPresent();
    }

    @Override
    public Optional<Account> choosePassword(LinkTokenDigest link, PasswordHash next, Instant now) {
        return working(link, LinkPurpose.NEW_PASSWORD, now).flatMap(found -> {
            accounts.choosePassword(found.accountId(), next);
            accounts.confirmEmail(found.accountId());
            open.removeIf(other -> other.accountId() == found.accountId());
            return accounts.findById(found.accountId());
        });
    }

    @Override
    public Optional<PasswordLogin> findByAccountId(long accountId) {
        return accounts.findByAccountId(accountId);
    }

    @Override
    public EmailCorrection correctEmail(NewEmailLink link) {
        if (accounts.findById(link.accountId()).orElseThrow().emailConfirmed()) {
            return EmailCorrection.ALREADY_CONFIRMED;
        }
        if (accounts.findByEmail(link.email()).filter(login -> login.account().id() != link.accountId()).isPresent()) {
            return EmailCorrection.EMAIL_TAKEN;
        }
        if (tooMany(link)) {
            return EmailCorrection.TOO_MANY_LINKS;
        }
        accounts.correctEmail(link.accountId(), link.email());
        open.removeIf(other -> other.accountId() == link.accountId());
        createIfAllowed(link);
        return EmailCorrection.CORRECTED;
    }

    private Optional<NewEmailLink> working(LinkTokenDigest digest, LinkPurpose purpose, Instant now) {
        return open.stream().filter(link -> link.digest().equals(digest) && link.purpose() == purpose
                && link.expiresAt().isAfter(now)).findFirst();
    }

    private boolean tooMany(NewEmailLink next) {
        return created.stream().filter(link -> link.accountId() == next.accountId()
                && link.purpose() == next.purpose() && link.createdAt().isAfter(next.anHourBefore()))
                .count() >= NewEmailLink.MOST_PER_HOUR;
    }
}
