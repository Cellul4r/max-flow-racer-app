package io.github.cellul4r.max_flow_racer.account.application.gateway;

import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Turns a password into the hash that is saved in its place, and checks a typed password against it. */
public interface PasswordHasher {

    /**
     * The password's hash. It is slow on purpose, so a stolen hash is hard to
     * guess: call it outside a database transaction. The same password gives a
     * different hash each time.
     */
    PasswordHash hash(Password password);

    /**
     * Whether the hash was made from this password. It takes as long as
     * {@link #hash(Password)}, so call it outside a database transaction too.
     */
    boolean matches(Password password, PasswordHash hash);
}
