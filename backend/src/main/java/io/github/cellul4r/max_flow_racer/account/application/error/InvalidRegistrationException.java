package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;

/**
 * The typed email, the typed password, or both can't be used. It names every
 * wrong field at once, so the person can fix them together. It says which rule
 * was broken and never carries what was typed.
 */
public final class InvalidRegistrationException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /** Null when the email is fine. */
    private final EmailProblem emailProblem;
    /** Null when the password is fine. */
    private final PasswordProblem passwordProblem;

    public InvalidRegistrationException(Optional<EmailProblem> emailProblem,
            Optional<PasswordProblem> passwordProblem) {
        super("The email or the password can't be used.");
        this.emailProblem = emailProblem.orElse(null);
        this.passwordProblem = passwordProblem.orElse(null);
    }

    public Optional<EmailProblem> emailProblem() {
        return Optional.ofNullable(emailProblem);
    }

    public Optional<PasswordProblem> passwordProblem() {
        return Optional.ofNullable(passwordProblem);
    }
}
