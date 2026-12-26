package io.github.cellul4r.max_flow_racer.account.application;

import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.SamePasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ChangePasswordGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/**
 * Someone who is logged in changes their password (HOST-AUTH HA-2e). They type
 * the current one too, so nobody at a computer left open can take over the
 * account. Every login of the account ends, because people often change a
 * password when somebody else knows it.
 */
public final class ChangePasswordUseCase {
    private final PasswordHasher hasher;
    private final ChangePasswordGateway passwords;
    private final BackgroundWork background;
    private final AccountEmailsGateway emails;

    public ChangePasswordUseCase(PasswordHasher hasher, ChangePasswordGateway passwords, BackgroundWork background,
            AccountEmailsGateway emails) {
        if (hasher == null || passwords == null || background == null || emails == null) {
            throw new IllegalArgumentException("Change password dependencies must not be null");
        }
        this.hasher = hasher;
        this.passwords = passwords;
        this.background = background;
        this.emails = emails;
    }

    /**
     * Changes the password, ends every login of the account, and returns the
     * account. Its owner then gets an email about the change.
     *
     * @throws InvalidNewPasswordException when the new password breaks a rule
     * @throws WrongCurrentPasswordException when the current one is wrong, or was changed in the meantime
     * @throws SamePasswordException when the new password is the current one
     */
    public Account execute(long accountId, String currentPassword, String newPassword) {
        requireValid(newPassword);
        PasswordLogin saved = passwords.findByAccountId(accountId).orElseThrow(WrongCurrentPasswordException::new);
        CurrentPassword.require(currentPassword, saved.passwordHash(), hasher);
        Password next = Password.of(newPassword);
        if (next.equals(Password.of(currentPassword))) {
            throw new SamePasswordException();
        }

        PasswordHash nextHash = hasher.hash(next);
        if (!passwords.changeAndEndLogins(accountId, saved.passwordHash(), nextHash)) {
            throw new WrongCurrentPasswordException();
        }
        Email owner = saved.account().email();
        background.doLater("password-changed email", () -> emails.passwordChanged(owner));
        return saved.account();
    }

    private static void requireValid(String newPassword) {
        Password.validate(newPassword).ifPresent(problem -> {
            throw new InvalidNewPasswordException(problem);
        });
    }
}
