package io.github.cellul4r.max_flow_racer.account.application.support;

import java.security.SecureRandom;
import java.time.Instant;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Ann and Ben, who registered with the password blue-river7, and everything a use case with links needs. */
public final class LinkFixtures {
    public static final Instant TEN = Instant.parse("2026-12-26T10:00:00Z");

    public final InMemoryAccounts accounts = new InMemoryAccounts();
    public final InMemoryGoogleLogins googleLogins = new InMemoryGoogleLogins(accounts);
    public final InMemoryEmailLinks links = new InMemoryEmailLinks(accounts);
    public final FakePasswordHasher hasher = new FakePasswordHasher();
    public final WaitingWork background = new WaitingWork();
    public final SentEmails emails = new SentEmails();
    public final TestClock clock = new TestClock(TEN);
    public final SecureRandom random = new SecureRandom();
    public final Account ann = register("ann@school.com");
    public final Account ben = register("ben@school.com");

    private Account register(String email) {
        return accounts.createIfEmailFree(
                new NewAccount(Email.of(email), new PasswordHash("$test$blue-river7"), TEN)).orElseThrow();
    }

    /** Somebody new, whose account has no password. */
    public Account logInWithGoogle(String googleId, String email) {
        return googleLogins.createIfEmailFree(new GoogleIdentity(googleId, Email.of(email), true, true), TEN)
                .orElseThrow();
    }

    public boolean isConfirmed(Account account) {
        return accounts.findById(account.id()).orElseThrow().emailConfirmed();
    }

    public String passwordOf(String email) {
        return accounts.hashesByEmail().get(email).substring("$test$".length());
    }
}
