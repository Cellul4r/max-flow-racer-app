package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import java.util.List;
import java.util.Objects;

import io.github.cellul4r.max_flow_racer.livesession.domain.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/**
 * A player's own seat, with what the player needs to know about the game it
 * is in: its title, its state, and its rounds in order. The rounds carry
 * their problem IDs; the player's response leaves them out (FR-027).
 */
public record PlayerSeat(Participant participant, String sessionTitle, SessionState sessionState,
        List<SessionRound> rounds) {

    public PlayerSeat {
        if (participant == null || sessionTitle == null || sessionState == null || rounds == null
                || rounds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Player seat values must not be null");
        }
        rounds = List.copyOf(rounds);
    }
}
