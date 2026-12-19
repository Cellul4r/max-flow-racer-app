package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerRoundGateway;

/**
 * Test stand-in for live-session's seats and rounds: each seat token names one
 * player, and each player's game has the rounds added for them. It counts the
 * round lookups, so a test can show the seat is checked first.
 */
final class InMemoryPlayerRounds implements PlayerRoundGateway {
    private record PlayerRound(long participantId, int roundNumber) {
    }

    private final Map<String, Long> seats = new HashMap<>();
    private final Map<PlayerRound, Long> rounds = new HashMap<>();
    private int roundLookups;

    InMemoryPlayerRounds seat(String seatToken, long participantId) {
        seats.put(seatToken, participantId);
        return this;
    }

    InMemoryPlayerRounds round(long participantId, int roundNumber, long roundId) {
        rounds.put(new PlayerRound(participantId, roundNumber), roundId);
        return this;
    }

    int roundLookups() {
        return roundLookups;
    }

    @Override
    public Optional<Long> findActivePlayer(String seatToken) {
        return Optional.ofNullable(seats.get(seatToken));
    }

    @Override
    public Optional<Long> findRoundOfPlayer(long participantId, int roundNumber) {
        roundLookups++;
        return Optional.ofNullable(rounds.get(new PlayerRound(participantId, roundNumber)));
    }
}
