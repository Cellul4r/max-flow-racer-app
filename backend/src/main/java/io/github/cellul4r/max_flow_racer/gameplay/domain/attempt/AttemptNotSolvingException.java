package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.io.Serial;

/** The attempt is no longer {@link AttemptStatus#SOLVING}, so it accepts no more actions. */
public final class AttemptNotSolvingException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public AttemptNotSolvingException() {
        super("This attempt is finished.");
    }
}
