package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Saves the email and password of development host 1 configured in {@code .env.dev}. */
public interface DevHostAccountGateway {

    /**
     * Gives account 1 this email (confirmed at {@code now}) and password hash,
     * creating account 1 first when no row has ID 1 yet.
     */
    void upsertHostOne(Email email, PasswordHash passwordHash, Instant now);
}
