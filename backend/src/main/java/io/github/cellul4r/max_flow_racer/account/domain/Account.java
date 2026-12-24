package io.github.cellul4r.max_flow_racer.account.domain;

import java.time.Instant;

/** A saved account. It never carries the password hash, so no page or log can show it by accident. */
public record Account(long id, Email email, Instant createdAt) {

    public Account {
        if (id < 1) {
            throw new IllegalArgumentException("Account ID must be positive");
        }
        if (email == null || createdAt == null) {
            throw new IllegalArgumentException("An account needs an email and a time");
        }
    }
}
