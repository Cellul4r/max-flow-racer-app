package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** Someone registered this email before. Its message is the sentence the person sees. */
public final class EmailAlreadyUsedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public EmailAlreadyUsedException() {
        super("This email already has an account. Log in instead.");
    }
}
