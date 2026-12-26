package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ChooseNewPasswordGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/**
 * Someone who forgot their password opened the link in the email and chooses a
 * new one (HOST-AUTH HA-6). Every login of the account ends, and nobody is
 * logged in by the link: they log in with the new password.
 */
public final class ChooseNewPasswordUseCase {
    private final PasswordHasher hasher;
    private final ChooseNewPasswordGateway links;
    private final Clock clock;
    private final BackgroundWork background;
    private final AccountEmailsGateway emails;

    public ChooseNewPasswordUseCase(PasswordHasher hasher, ChooseNewPasswordGateway links, Clock clock,
            BackgroundWork background, AccountEmailsGateway emails) {
        if (hasher == null || links == null || clock == null || background == null || emails == null) {
            throw new IllegalArgumentException("Choose new password dependencies must not be null");
        }
        this.hasher = hasher;
        this.links = links;
        this.clock = clock;
        this.background = background;
        this.emails = emails;
    }

    /**
     * Uses the link up and saves the new password. The link is checked first,
     * because hashing is slow and needs a lot of memory, and once more when
     * the password is saved.
     *
     * @throws LinkNotWorkingException when the link was used, replaced or is too old
     * @throws InvalidNewPasswordException when the password breaks a rule; the link goes on working
     */
    public void execute(String link, String newPassword) {
        LinkTokenDigest digest = LinkToken.read(link).map(LinkToken::digest)
                .filter(typed -> links.canChoosePassword(typed, clock.instant()))
                .orElseThrow(LinkNotWorkingException::new);
        Password.validate(newPassword).ifPresent(problem -> {
            throw new InvalidNewPasswordException(problem);
        });
        PasswordHash next = hasher.hash(Password.of(newPassword));
        Email owner = links.choosePassword(digest, next, clock.instant())
                .orElseThrow(LinkNotWorkingException::new).email();
        background.doLater("password-changed email", () -> emails.passwordChanged(owner));
    }
}
