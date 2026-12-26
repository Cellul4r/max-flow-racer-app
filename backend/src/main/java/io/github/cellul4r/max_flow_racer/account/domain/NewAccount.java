package io.github.cellul4r.max_flow_racer.account.domain;

import java.time.Instant;

/** An account to save: it has no ID yet, and its password is already a hash. */
public record NewAccount(Email email, PasswordHash passwordHash, Instant createdAt) {

    public NewAccount {
        if (email == null || passwordHash == null || createdAt == null) {
            throw new IllegalArgumentException("A new account needs an email, a password hash and a time");
        }
    }
}
