package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/**
 * The email and the password don't belong together. It never says which one is
 * wrong, so nobody can use the login to find out which emails have an account.
 * Its message is the sentence the person sees.
 */
public final class WrongLoginException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public WrongLoginException() {
        super("Wrong email or password. Please try again.");
    }
}
