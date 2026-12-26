package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * A player's own seat, with what the player needs to know about the game it
 * is in: its title, its state, its rounds in order, since when its host is
 * away, and why it ended. The rounds carry their problem IDs; the player's
 * response leaves them out (FR-027). The absence is the stored one: the
 * response keeps it silent during the grace (LS-7f).
 */
public record PlayerSeat(Participant participant, String sessionTitle, SessionState sessionState,
        List<SessionRound> rounds, HostAbsence hostAbsence, Optional<GameEndReason> endReason) {

    public PlayerSeat {
        if (participant == null || sessionTitle == null || sessionState == null || rounds == null
                || rounds.stream().anyMatch(Objects::isNull) || hostAbsence == null || endReason == null) {
            throw new IllegalArgumentException("Player seat values must not be null");
        }
        rounds = List.copyOf(rounds);
    }
}
