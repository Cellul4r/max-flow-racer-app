package io.github.cellul4r.max_flow_racer.problem.application;

import java.io.Serial;

/** A caller-supplied value that is structurally invalid, such as a non-positive ID. */
public final class InvalidProblemRequestException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidProblemRequestException(String message) {
        super(message);
    }
}
