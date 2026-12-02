package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

/** The attempt is no longer {@link AttemptStatus#SOLVING}, so it accepts no more actions. */
public final class AttemptNotSolvingException extends RuntimeException {
    public AttemptNotSolvingException() {
        super("This attempt is finished.");
    }
}
