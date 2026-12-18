package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * The round's door: an attempt save holds it open, and ending the round shuts
 * it (FR-049, FR-112). Saves in one round go through together and never wait
 * for each other; ending the round waits until the saves already inside have
 * committed, and every save after that is refused. The live-session module
 * implements this port, so gameplay never depends on it.
 */
public interface RoundDoorGateway {

    /**
     * Must run inside the caller's transaction. Waits while the round is
     * being ended, then keeps it from ending until the caller commits. Returns
     * false when the round has ended or does not exist.
     */
    boolean enterIfNotEnded(long roundId);
}
