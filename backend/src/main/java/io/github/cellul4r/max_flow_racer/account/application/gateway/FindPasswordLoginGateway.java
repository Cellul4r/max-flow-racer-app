package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/** Finds what a password login is checked against. */
public interface FindPasswordLoginGateway {

    /**
     * The account with this email and the hash of its password. Returns empty
     * when no account has the email, and also when the account has no password,
     * so nobody can log in to it with one.
     */
    Optional<PasswordLogin> findByEmail(Email email);
}
