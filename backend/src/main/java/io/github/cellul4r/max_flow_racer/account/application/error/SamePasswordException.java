package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** The new password is the one the account already has. Its message is the sentence the person sees. */
public final class SamePasswordException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public SamePasswordException() {
        super("This is already your password. Choose a new one.");
    }
}
