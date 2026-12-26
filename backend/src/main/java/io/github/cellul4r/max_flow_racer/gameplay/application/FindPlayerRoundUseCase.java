package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.NotInGameException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.UnknownRoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerRoundGateway;

/**
 * Turns the seat cookie and the round number in the URL into the player's own
 * attempt key, so the action use cases act only on that player's attempt in
 * their own game (NFR-020, NFR-025); a client never names a participant. The
 * seat is checked first, so a request without one learns nothing about rounds.
 */
public final class FindPlayerRoundUseCase {
    private final PlayerRoundGateway players;

    public FindPlayerRoundUseCase(PlayerRoundGateway players) {
        if (players == null) {
            throw new IllegalArgumentException("Player round gateway must not be null");
        }
        this.players = players;
    }

    public AttemptKey execute(Optional<String> seatToken, int roundNumber) {
        if (seatToken == null) {
            throw new IllegalArgumentException("Seat token must not be null");
        }
        long participantId = seatToken.flatMap(players::findActivePlayer).orElseThrow(NotInGameException::new);
        requirePositive(roundNumber);
        long roundId = players.findRoundOfPlayer(participantId, roundNumber).orElseThrow(UnknownRoundException::new);
        return new AttemptKey(roundId, participantId);
    }

    private static void requirePositive(int roundNumber) {
        if (roundNumber < 1) {
            throw new InvalidAttemptRequestException("Round number must be positive");
        }
    }
}
