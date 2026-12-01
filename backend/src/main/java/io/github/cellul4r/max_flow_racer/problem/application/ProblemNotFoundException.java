package io.github.cellul4r.max_flow_racer.problem.application;

/** A problem that is missing or owned by someone else; both look the same to the caller. */
public final class ProblemNotFoundException extends RuntimeException {
    public ProblemNotFoundException() {
        super("Problem not found");
    }
}
