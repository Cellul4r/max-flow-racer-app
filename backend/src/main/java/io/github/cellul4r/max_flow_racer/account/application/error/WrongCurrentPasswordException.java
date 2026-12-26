package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** Only someone who knows the account's password may change it. Its message is the sentence the person sees. */
public final class WrongCurrentPasswordException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public WrongCurrentPasswordException() {
        super("Your current password is wrong. Please try again.");
    }
}
