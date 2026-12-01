package io.github.cellul4r.max_flow_racer.problem.application;

/** A caller-supplied value that is structurally invalid, such as a non-positive ID. */
public final class InvalidProblemRequestException extends RuntimeException {
    public InvalidProblemRequestException(String message) {
        super(message);
    }
}
