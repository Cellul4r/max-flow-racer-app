package io.github.cellul4r.max_flow_racer.livesession.application.gateway.round;

import java.util.Optional;

/** Which game and round number a round's database ID is, the ID gameplay knows (LS-6d). */
@FunctionalInterface
public interface RoundPlaceGateway {

    /** Empty for a round that does not exist. */
    Optional<RoundPlace> findPlace(long roundId);
}
