package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** The account got every link that it can get in an hour. Its message is the sentence the person sees. */
public final class TooManyEmailsException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public TooManyEmailsException() {
        super("We already sent you 3 emails in the last hour. Please look in your spam folder, or try again later.");
    }
}
