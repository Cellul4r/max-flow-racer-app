package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

/**
 * The game's standings add up every ended round's points (FR-082); equal
 * totals share a rank and stay in join order (owner, 2026-12-15).
 */
class SessionStandingsTest {

    /** Players in join order. */
    private static final long ANA = 11;
    private static final long BEN = 12;
    private static final long CAT = 13;
    private static final List<Long> THREE_PLAYERS = List.of(ANA, BEN, CAT);

    @Test
    void totalsAddUpEveryRoundAndEqualTotalsShareARank() {
        RoundResults first = new RoundResults(1, List.of(won(ANA, 800, 1), won(CAT, 500, 2), closed(BEN, 3)));
        RoundResults second = new RoundResults(2, List.of(won(BEN, 950, 1), won(CAT, 400, 2), won(ANA, 100, 3)));

        SessionStandings standings = SessionStandings.of(THREE_PLAYERS, List.of(first, second));

        assertEquals(List.of(
                new PlayerStanding(BEN, 950, 1),
                new PlayerStanding(ANA, 900, 2),
                new PlayerStanding(CAT, 900, 2)), standings.rows());
    }

    @Test
    void beforeAnyRoundHasEndedEveryoneSharesFirstPlaceOnZero() {
        SessionStandings standings = SessionStandings.of(THREE_PLAYERS, List.of());

        assertEquals(List.of(
                new PlayerStanding(ANA, 0, 1),
                new PlayerStanding(BEN, 0, 1),
                new PlayerStanding(CAT, 0, 1)), standings.rows());
    }

    @Test
    void aPlayerMissingFromARoundScoresNothingForIt() {
        RoundResults first = new RoundResults(1, List.of(won(BEN, 300, 1)));

        SessionStandings standings = SessionStandings.of(List.of(ANA, BEN), List.of(first));

        assertEquals(List.of(new PlayerStanding(BEN, 300, 1), new PlayerStanding(ANA, 0, 2)), standings.rows());
    }

    @Test
    void playersWhoAreNotActiveAreLeftOut() {
        RoundResults first = new RoundResults(1, List.of(won(BEN, 300, 1), won(ANA, 200, 2)));

        SessionStandings standings = SessionStandings.of(List.of(ANA), List.of(first));

        assertEquals(List.of(new PlayerStanding(ANA, 200, 1)), standings.rows());
    }

    @Test
    void aRoundCountsOnlyOnce() {
        RoundResults first = new RoundResults(1, List.of(won(ANA, 800, 1)));

        assertThrows(IllegalArgumentException.class,
                () -> SessionStandings.of(List.of(ANA), List.of(first, first)));
    }

    @Test
    void badValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> SessionStandings.of(List.of(ANA, ANA), List.of()));
        assertThrows(IllegalArgumentException.class, () -> SessionStandings.of(null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> SessionStandings.of(List.of(ANA), null));
        PlayerStanding line = new PlayerStanding(ANA, 0, 1);
        assertThrows(IllegalArgumentException.class, () -> new SessionStandings(List.of(line, line)));
        assertThrows(IllegalArgumentException.class, () -> new SessionStandings(null));
    }

    @Test
    void aStandingHasAPlayerPointsAndARank() {
        assertDoesNotThrow(() -> new PlayerStanding(ANA, 2500, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlayerStanding(0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlayerStanding(ANA, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlayerStanding(ANA, 0, 0));
    }

    private static PlayerRoundResult won(long player, int points, int rank) {
        return new PlayerRoundResult(player, AttemptStatus.VERIFIED_FINISHED, points, Optional.of(WHISTLE), 0, rank);
    }

    private static PlayerRoundResult closed(long player, int rank) {
        return new PlayerRoundResult(player, AttemptStatus.TIMEOUT, 0, Optional.empty(), 0, rank);
    }
}
