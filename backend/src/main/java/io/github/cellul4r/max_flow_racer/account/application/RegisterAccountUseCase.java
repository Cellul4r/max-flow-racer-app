package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidRegistrationException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;

/**
 * FR-002: someone registers with an email and a password. The password is
 * hashed before the account is saved, because hashing is slow on purpose and
 * must not hold a database connection. Whether the email is free is decided
 * by the save itself, so two people can't get the same one.
 */
public final class RegisterAccountUseCase {
    private final PasswordHasher hasher;
    private final CreateAccountGateway accounts;
    private final Clock clock;

    public RegisterAccountUseCase(PasswordHasher hasher, CreateAccountGateway accounts, Clock clock) {
        if (hasher == null || accounts == null || clock == null) {
            throw new IllegalArgumentException("Register account dependencies must not be null");
        }
        this.hasher = hasher;
        this.accounts = accounts;
        this.clock = clock;
    }

    /**
     * Saves the account and returns it with its new ID.
     *
     * @throws InvalidRegistrationException when the email, the password, or both break a rule
     * @throws EmailAlreadyUsedException when the email already has an account
     */
    public Account execute(String email, String password) {
        requireValid(email, password);
        PasswordHash hash = hasher.hash(Password.of(password));
        return accounts.createIfEmailFree(new NewAccount(Email.of(email), hash, clock.instant()))
                .orElseThrow(EmailAlreadyUsedException::new);
    }

    private static void requireValid(String email, String password) {
        Optional<EmailProblem> emailProblem = Email.validate(email);
        Optional<PasswordProblem> passwordProblem = Password.validate(password);
        if (emailProblem.isPresent() || passwordProblem.isPresent()) {
            throw new InvalidRegistrationException(emailProblem, passwordProblem);
        }
    }
}
