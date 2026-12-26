package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/**
 * The email has an account that this person at Google may not open: Google
 * doesn't vouch for the address, or the account belongs to somebody else at
 * Google. Its message is the sentence the person sees.
 */
public final class GoogleLoginRefusedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public GoogleLoginRefusedException() {
        super("This email already has an account. Please log in with your password.");
    }
}
