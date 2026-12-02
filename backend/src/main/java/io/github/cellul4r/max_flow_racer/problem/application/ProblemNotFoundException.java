package io.github.cellul4r.max_flow_racer.problem.application;

import java.io.Serial;

/** A problem that is missing or owned by someone else; both look the same to the caller. */
public final class ProblemNotFoundException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public ProblemNotFoundException() {
        super("Problem not found");
    }
}
