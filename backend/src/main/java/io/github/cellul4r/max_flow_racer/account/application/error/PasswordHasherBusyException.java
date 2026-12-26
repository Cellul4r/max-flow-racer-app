package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** Too many passwords are being hashed right now; trying again soon works. Its message is what the person sees. */
public final class PasswordHasherBusyException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public PasswordHasherBusyException() {
        super("We're busy right now. Please try again in a moment.");
    }
}
