package io.github.cellul4r.max_flow_racer.livesession.application.round;

import java.time.Clock;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace;

/**
 * FR-044: once every active player has a verified finish, the round ends as
 * ALL_FINISHED without waiting for its deadline. A player who has not
 * finished, connected or not, keeps it running. LS-5 calls this after each
 * verified final answer; two last finishes at once end the round once, and
 * that end is announced with the round's results (LS-6c).
 */
public final class EndRoundIfAllFinishedUseCase {
    private final EndRoundGateway rounds;
    private final Clock clock;
    private final RoundEndAnnouncer announcer;

    public EndRoundIfAllFinishedUseCase(EndRoundGateway rounds, Clock clock, RoundEndAnnouncer announcer) {
        if (rounds == null || clock == null || announcer == null) {
            throw new IllegalArgumentException("End round dependencies must not be null");
        }
        this.rounds = rounds;
        this.clock = clock;
        this.announcer = announcer;
    }

    /** True when this call ended the round. */
    public boolean execute(long roundId) {
        if (roundId <= 0) {
            throw new IllegalArgumentException("Round ID must be positive");
        }
        Optional<RoundPlace> ended = rounds.endIfAllFinished(roundId, clock.instant());
        ended.ifPresent(round -> announcer.announce(round.sessionId(), round.roundNumber()));
        return ended.isPresent();
    }
}
