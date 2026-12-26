package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.OpenSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/**
 * What {@link JoinLobbyGateway#join} found: the storage reports what happened
 * and each outcome knows what it means for the player. Callers need no
 * switch, so a new outcome is a new record with its own
 * {@link #participantOrThrow()}.
 */
public sealed interface JoinResult {

    /** The saved seat, or the player-facing error that explains why there is none. */
    Participant participantOrThrow();

    /** The seat was saved. */
    record Joined(Participant participant) implements JoinResult {
        public Joined {
            if (participant == null) {
                throw new IllegalArgumentException("Joined participant must not be null");
            }
        }

        @Override
        public Participant participantOrThrow() {
            return participant;
        }
    }

    /** The game exists but the lobby rule refused the player; nothing was saved. */
    record Refused(JoinRefusal reason) implements JoinResult {
        public Refused {
            if (reason == null) {
                throw new IllegalArgumentException("Refusal reason must not be null");
            }
        }

        @Override
        public Participant participantOrThrow() {
            throw new JoinRefusedException(reason);
        }
    }

    /** No unfinished game uses the code; nothing was saved. */
    record NoOpenSession() implements JoinResult {
        @Override
        public Participant participantOrThrow() {
            throw new OpenSessionNotFoundException();
        }
    }
}
