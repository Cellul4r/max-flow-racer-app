package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/** Google has not checked this person's email, so it proves nothing. Its message is the sentence the person sees. */
public final class GoogleEmailNotConfirmedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public GoogleEmailNotConfirmedException() {
        super("Google hasn't confirmed your email yet. Please register with a password.");
    }
}
