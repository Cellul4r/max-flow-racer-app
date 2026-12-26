package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

/**
 * A link from an email that was used, replaced by a newer one, is too old, or
 * never existed. It never says which. Its message is the sentence the person sees.
 */
public final class LinkNotWorkingException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public LinkNotWorkingException() {
        super("This link doesn't work any more. Please ask for a new one.");
    }
}
