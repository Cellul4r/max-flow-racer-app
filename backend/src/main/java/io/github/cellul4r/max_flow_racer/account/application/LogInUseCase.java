package io.github.cellul4r.max_flow_racer.account.application;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.error.WrongLoginException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindPasswordLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/**
 * FR-002: someone logs in with an email and a password. Every refusal is the
 * same, and an unknown email takes as long as a wrong password, so the login
 * never shows which emails have an account.
 */
public final class LogInUseCase {
    private final PasswordHasher hasher;
    private final FindPasswordLoginGateway logins;

    public LogInUseCase(PasswordHasher hasher, FindPasswordLoginGateway logins) {
        if (hasher == null || logins == null) {
            throw new IllegalArgumentException("Log in dependencies must not be null");
        }
        this.hasher = hasher;
        this.logins = logins;
    }

    /**
     * Returns the account that the email and the password belong to.
     *
     * @throws WrongLoginException when they don't belong together, whatever the reason
     */
    public Account execute(String email, String password) {
        if (Email.validate(email).isPresent() || Password.validate(password).isPresent()) {
            throw new WrongLoginException();
        }
        Password typed = Password.of(password);
        Optional<PasswordLogin> login = logins.findByEmail(Email.of(email));
        if (login.isEmpty()) {
            hasher.hash(typed);
            throw new WrongLoginException();
        }
        if (!hasher.matches(typed, login.get().passwordHash())) {
            throw new WrongLoginException();
        }
        return login.get().account();
    }
}
