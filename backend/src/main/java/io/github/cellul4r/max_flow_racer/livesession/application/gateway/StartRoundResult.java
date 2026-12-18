package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import io.github.cellul4r.max_flow_racer.livesession.application.error.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.RoundControlRefusal;

/**
 * What {@link StartRoundGateway#startRound} found. Like {@link JoinResult},
 * each outcome knows what it means for the host, so callers need no switch.
 */
public sealed interface StartRoundResult {

    /** The game with the round started, or the host-facing error that explains why it did not start. */
    GameSession sessionOrThrow();

    /** The round's countdown started and was saved. */
    record Started(GameSession session) implements StartRoundResult {
        public Started {
            if (session == null) {
                throw new IllegalArgumentException("Started session must not be null");
            }
        }

        @Override
        public GameSession sessionOrThrow() {
            return session;
        }
    }

    /** The game's rules refused the start; nothing was saved. A round number the game lacks is not found. */
    record Refused(RoundControlRefusal reason) implements StartRoundResult {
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
    record NoSession() implements StartRoundResult {
        @Override
        public GameSession sessionOrThrow() {
            throw new GameSessionNotFoundException();
        }
    }
}
