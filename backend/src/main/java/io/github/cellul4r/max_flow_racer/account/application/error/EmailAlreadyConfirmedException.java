package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** There is nothing left to confirm or correct. Its message is the sentence the person sees. */
public final class EmailAlreadyConfirmedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public EmailAlreadyConfirmedException() {
        super("Your email is already confirmed.");
    }
}
