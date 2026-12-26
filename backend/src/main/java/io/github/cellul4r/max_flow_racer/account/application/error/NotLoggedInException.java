package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** Only someone who is logged in can do this. Its message is the sentence the person sees. */
public final class NotLoggedInException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public NotLoggedInException() {
        super("Please log in first.");
    }
}
