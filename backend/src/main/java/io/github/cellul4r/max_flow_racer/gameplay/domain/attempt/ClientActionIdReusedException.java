package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

/** The client sent a known action ID with a different action; it must use a new ID. Nothing changes. */
public final class ClientActionIdReusedException extends RuntimeException {
    public ClientActionIdReusedException() {
        super("This action ID was already used for a different action.");
    }
}
