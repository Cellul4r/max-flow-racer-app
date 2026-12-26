package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.util.OptionalInt;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/**
 * What the host's "End game" did (LS-8d), so it can be announced: the game as
 * it is now, the round that ended with it, if one was running, and whether
 * this call closed the game. It did not when the game had already finished,
 * or when the ended round was its last one, which completes the game.
 */
public record EndedGame(GameSession game, OptionalInt endedRound, boolean closed) {

    public EndedGame {
        if (game == null || endedRound == null) {
            throw new IllegalArgumentException("Ended game values must not be null");
        }
    }
}
