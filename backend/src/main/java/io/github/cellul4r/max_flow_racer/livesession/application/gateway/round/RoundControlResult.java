package io.github.cellul4r.max_flow_racer.livesession.application.gateway.round;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;

/**
 * What the host's start ({@link StartRoundGateway#startRound}), skipped
 * countdown ({@link SkipCountdownGateway#skipCountdown}), or end
 * ({@link EndRoundGateway#endByHost}) of a round found. Like
 * {@code JoinResult}, each outcome knows what it means for the host, so
 * callers need no switch.
 */
public sealed interface RoundControlResult {

    /** The game with the round changed, or the host-facing error that explains why not. */
    GameSession sessionOrThrow();

    /** The round was started or ended, or its countdown skipped, and the game was saved. */
    record Done(GameSession session) implements RoundControlResult {
        public Done {
            if (session == null) {
                throw new IllegalArgumentException("Changed session must not be null");
            }
        }

        @Override
        public GameSession sessionOrThrow() {
            return session;
        }
    }

    /** The game's rules refused; nothing was saved. A round number the game lacks is not found. */
    record Refused(RoundControlRefusal reason) implements RoundControlResult {
        public Refused {
            if (reason == null) {
                throw new IllegalArgumentException("Refusal reason must not be null");
            }
        }

        @Override
        public GameSession sessionOrThrow() {
            if (reason == RoundControlRefusal.NO_SUCH_ROUND) {
                throw new RoundNotFoundException();
            }
            throw new RoundControlRefusedException(reason);
        }
    }

    /** The game is missing or hosted by someone else; nothing was saved. */
    record NoSession() implements RoundControlResult {
        @Override
        public GameSession sessionOrThrow() {
            throw new GameSessionNotFoundException();
        }
    }
}
