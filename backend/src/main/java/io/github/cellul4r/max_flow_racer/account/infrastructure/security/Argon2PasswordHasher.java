package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/**
 * Hashes passwords with Argon2id, using the minimum settings that OWASP's
 * Password Storage Cheat Sheet recommends. Spring's own defaults use a little
 * less memory. The settings are written inside each hash, so raising them
 * later does not break the passwords saved before.
 */
public final class Argon2PasswordHasher implements PasswordHasher {
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final int THREADS = 1;
    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ROUNDS = 2;

    private final Argon2PasswordEncoder encoder =
            new Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, THREADS, MEMORY_KIB, ROUNDS);

    @Override
    public PasswordHash hash(Password password) {
        if (password == null) {
            throw new IllegalArgumentException("Password must not be null");
        }
        return new PasswordHash(encoder.encode(password.value()));
    }

    @Override
    public boolean matches(Password password, PasswordHash hash) {
        if (password == null || hash == null) {
            throw new IllegalArgumentException("Password and hash must not be null");
        }
        return encoder.matches(password.value(), hash.value());
    }
}
