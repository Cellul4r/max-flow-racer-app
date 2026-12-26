package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.error.GoogleEmailNotConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.GoogleLoginRefusedException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.GoogleLoginGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AddedGoogleLogin;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;

/**
 * Someone comes back from Google, which says who they are (HOST-AUTH HA-5).
 * The first time they get an account, or Google opens the one that already has
 * their email. After that only Google's number for them counts.
 */
public final class LogInWithGoogleUseCase {
    private final GoogleLoginGateway logins;
    private final Clock clock;
    private final BackgroundWork background;
    private final AccountEmailsGateway emails;

    public LogInWithGoogleUseCase(GoogleLoginGateway logins, Clock clock, BackgroundWork background,
            AccountEmailsGateway emails) {
        if (logins == null || clock == null || background == null || emails == null) {
            throw new IllegalArgumentException("Log in with Google dependencies must not be null");
        }
        this.logins = logins;
        this.clock = clock;
        this.background = background;
        this.emails = emails;
    }

    /**
     * Returns the account that this person opens. It looks for a known person
     * once more at the end, because a second click at the same moment may have
     * been faster.
     *
     * @throws GoogleEmailNotConfirmedException when they are new and Google has not checked their email
     * @throws GoogleLoginRefusedException when the email has an account that they may not open
     */
    public Account execute(GoogleIdentity person) {
        return logins.findByGoogleId(person.googleId())
                .or(() -> firstTime(person))
                .or(() -> logins.findByGoogleId(person.googleId()))
                .orElseThrow(GoogleLoginRefusedException::new);
    }

    /** Empty when the email has an account that this person doesn't open. */
    private Optional<Account> firstTime(GoogleIdentity person) {
        if (!person.emailConfirmed()) {
            throw new GoogleEmailNotConfirmedException();
        }
        Instant now = clock.instant();
        Optional<Account> created = logins.createIfEmailFree(person, now);
        if (created.isPresent() || !person.vouchesForEmail()) {
            return created;
        }
        Optional<AddedGoogleLogin> added = logins.addToAccount(person, now);
        added.ifPresent(this::tellOwner);
        return added.map(AddedGoogleLogin::account);
    }

    private void tellOwner(AddedGoogleLogin added) {
        Email owner = added.account().email();
        if (added.passwordRemoved()) {
            background.doLater("password-removed email", () -> emails.passwordRemoved(owner));
        } else {
            background.doLater("Google-login-added email", () -> emails.googleLoginAdded(owner));
        }
    }
}
