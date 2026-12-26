package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;
import java.util.random.RandomGenerator;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidEmailException;
import io.github.cellul4r.max_flow_racer.account.application.error.TooManyEmailsException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CorrectEmailGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/**
 * Someone mistyped their email when they registered, so no link ever reaches
 * them, and corrects it (HOST-AUTH HA-6). A confirmed email stays, because
 * "Forgot password?" sends its links there. They type their password too, so
 * nobody at a computer left open can send those links to themselves.
 */
public final class CorrectEmailUseCase {
    private final PasswordHasher hasher;
    private final CorrectEmailGateway accounts;
    private final RandomGenerator random;
    private final Clock clock;
    private final BackgroundWork background;
    private final AccountEmailsGateway emails;

    public CorrectEmailUseCase(PasswordHasher hasher, CorrectEmailGateway accounts, RandomGenerator random,
            Clock clock, BackgroundWork background, AccountEmailsGateway emails) {
        if (hasher == null || accounts == null || random == null || clock == null || background == null
                || emails == null) {
            throw new IllegalArgumentException("Correct email dependencies must not be null");
        }
        this.hasher = hasher;
        this.accounts = accounts;
        this.random = random;
        this.clock = clock;
        this.background = background;
        this.emails = emails;
    }

    /**
     * Saves the corrected email, sends a link to it, and returns the account.
     *
     * @throws InvalidEmailException when it can't be an email
     * @throws EmailAlreadyConfirmedException when the account's email is already confirmed
     * @throws WrongCurrentPasswordException when the password is wrong
     * @throws EmailAlreadyUsedException when the email has another account
     * @throws TooManyEmailsException when they already got every link of this hour
     */
    public Account execute(long accountId, String email, String currentPassword) {
        Email.validate(email).ifPresent(problem -> {
            throw new InvalidEmailException(problem);
        });
        PasswordLogin saved = accounts.findByAccountId(accountId).orElseThrow(WrongCurrentPasswordException::new);
        if (saved.account().emailConfirmed()) {
            throw new EmailAlreadyConfirmedException();
        }
        CurrentPassword.require(currentPassword, saved.passwordHash(), hasher);
        Email corrected = Email.of(email);
        LinkToken link = LinkToken.random(random);
        save(new NewEmailLink(accountId, corrected, LinkPurpose.CONFIRM_EMAIL, link.digest(), clock.instant()));
        background.doLater("confirmation email", () -> emails.confirmEmail(corrected, link));
        return new Account(accountId, corrected, saved.account().createdAt(), false);
    }

    private void save(NewEmailLink link) {
        switch (accounts.correctEmail(link)) {
            case CORRECTED -> { }
            case EMAIL_TAKEN -> throw new EmailAlreadyUsedException();
            case ALREADY_CONFIRMED -> throw new EmailAlreadyConfirmedException();
            case TOO_MANY_LINKS -> throw new TooManyEmailsException();
        }
    }
}
