package io.github.cellul4r.max_flow_racer.account.application.support;

import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** A quick hasher whose hash shows the password it was made from, which a real hash never does. */
public final class FakePasswordHasher implements PasswordHasher {
    private final List<Password> hashed = new ArrayList<>();

    @Override
    public PasswordHash hash(Password password) {
        hashed.add(password);
        return hashOf(password);
    }

    @Override
    public boolean matches(Password password, PasswordHash hash) {
        return hashOf(password).equals(hash);
    }

    /** Every password that was hashed, in order. */
    public List<Password> hashed() {
        return List.copyOf(hashed);
    }

    private static PasswordHash hashOf(Password password) {
        return new PasswordHash("$test$" + password.value());
    }
}
