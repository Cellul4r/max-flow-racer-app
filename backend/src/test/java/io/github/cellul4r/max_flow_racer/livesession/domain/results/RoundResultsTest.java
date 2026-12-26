package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.endedRound;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.lobbyGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * One ended round's results: unfinished players are closed for the round's
 * end reason with 0 points, finishers are scored, and everyone is ranked by
 * points, then by the earlier finish; exact ties share a rank and stay in
 * join order (FR-045, FR-048, FR-077 to FR-080, FR-084).
 */
class RoundResultsTest {

    /** Round 1 opens 5 s after the whistle and runs 5 minutes. */
    private static final Instant GO = WHISTLE.plusSeconds(5);
    private static final Instant STOP = GO.plusSeconds(300);
    private static final SessionRound TIME_UP = endedRound(RoundEndReason.TIME_UP, STOP);
    private static final SessionRound HOST = endedRound(RoundEndReason.HOST, GO.plusSeconds(100));
    /** Round 1, started and not ended: its 5 minutes are still running. */
    private static final SessionRound RUNNING = lobbyGame(1).startRound(1, 1, WHISTLE).rounds().get(0);

    /** Players in join order. */
    private static final long ANA = 11;
    private static final long BEN = 12;
    private static final long CAT = 13;
    private static final long DAN = 14;
    private static final List<Long> FOUR_PLAYERS = List.of(ANA, BEN, CAT, DAN);

    @Test
    void finishersAreScoredAndRankedByPointsAndTheUnfinishedComeLast() {
        RoundResults results = RoundResults.of(TIME_UP, true, FOUR_PLAYERS, List.of(
                finished(ANA, GO.plusSeconds(150), 0),
                finished(BEN, GO.plusSeconds(60), 0),
                finished(CAT, GO.plusSeconds(60), 1),
                solving(DAN)));

        assertEquals(1, results.roundNumber());
        assertEquals(List.of(
                won(BEN, 800, GO.plusSeconds(60), 1),
                won(CAT, 750, GO.plusSeconds(60), 1, 2),
                won(ANA, 500, GO.plusSeconds(150), 3),
                closed(DAN, AttemptStatus.TIMEOUT, 4)), results.rows());
    }

    @Test
    void equalPointsGoToTheEarlierFinishWhateverTheJoinOrder() {
        // 239.9 s of 300 s left also rounds to 800 points.
        RoundResults results = RoundResults.of(TIME_UP, false, List.of(BEN, ANA), List.of(
                finished(BEN, GO.plusMillis(60_100), 0),
                finished(ANA, GO.plusSeconds(60), 0)));

        assertEquals(List.of(
                won(ANA, 800, GO.plusSeconds(60), 1),
                won(BEN, 800, GO.plusMillis(60_100), 2)), results.rows());
    }

    @Test
    void aFinisherOnZeroPointsStillRanksAboveThePlayersWhoDidNotFinish() {
        // 10 s left is 33 points, and five wrong final answers cost 250.
        RoundResults results = RoundResults.of(TIME_UP, true, List.of(BEN, ANA), List.of(
                finished(ANA, GO.plusSeconds(290), 5)));

        assertEquals(List.of(
                won(ANA, 0, GO.plusSeconds(290), 5, 1),
                closed(BEN, AttemptStatus.TIMEOUT, 2)), results.rows());
    }

    @Test
    void exactTiesShareARankAndKeepTheJoinOrder() {
        RoundResults results = RoundResults.of(TIME_UP, true, FOUR_PLAYERS, List.of(
                finished(ANA, GO.plusSeconds(60), 0),
                solving(CAT),
                finished(DAN, GO.plusSeconds(60), 0)));

        assertEquals(List.of(
                won(ANA, 800, GO.plusSeconds(60), 1),
                won(DAN, 800, GO.plusSeconds(60), 1),
                closed(BEN, AttemptStatus.TIMEOUT, 3),
                closed(CAT, AttemptStatus.TIMEOUT, 3)), results.rows());
    }

    static Stream<Arguments> unfinishedPlayersCloseForTheReason() {
        return Stream.of(
                arguments(TIME_UP, AttemptStatus.TIMEOUT),
                arguments(HOST, AttemptStatus.ENDED_BY_HOST));
    }

    @ParameterizedTest
    @MethodSource
    void unfinishedPlayersCloseForTheReason(SessionRound round, AttemptStatus closedAs) {
        RoundResults results = RoundResults.of(round, true, List.of(ANA, BEN), List.of(solving(ANA)));

        assertEquals(List.of(closed(ANA, closedAs, 1), closed(BEN, closedAs, 1)), results.rows());
    }

    @ParameterizedTest
    @MethodSource("unfinishedPlayersCloseForTheReason")
    void attemptsAlreadyClosedForTheReasonStayClosed(SessionRound round, AttemptStatus closedAs) {
        RoundResults results = RoundResults.of(round, true, List.of(ANA), List.of(unfinished(ANA, closedAs)));

        assertEquals(List.of(closed(ANA, closedAs, 1)), results.rows());
    }

    @Test
    void anAttemptClosedForAnotherReasonIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(HOST, true, List.of(ANA),
                List.of(unfinished(ANA, AttemptStatus.TIMEOUT))));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(TIME_UP, true, List.of(ANA),
                List.of(unfinished(ANA, AttemptStatus.ENDED_BY_HOST))));
    }

    @Test
    void eachLineCarriesItsWrongFinalAnswersAndAPlayerWithNoAttemptHasNone() {
        RoundResults results = RoundResults.of(TIME_UP, true, List.of(ANA, BEN, CAT), List.of(
                finished(ANA, GO.plusSeconds(60), 2),
                solving(BEN, 4)));

        assertEquals(List.of(
                won(ANA, 700, GO.plusSeconds(60), 2, 1),
                closed(BEN, AttemptStatus.TIMEOUT, 4, 2),
                closed(CAT, AttemptStatus.TIMEOUT, 0, 2)), results.rows());
    }

    @Test
    void wrongFinalAnswersCostNothingWithPenaltiesOffAsInEveryGuidedGame() {
        RoundResults results = RoundResults.of(TIME_UP, false, List.of(ANA), List.of(finished(ANA, GO, 3)));

        assertEquals(List.of(won(ANA, 1000, GO, 3, 1)), results.rows());
    }

    @Test
    void aRoundWhereEveryoneFinishedRanksThemAll() {
        SessionRound allFinished = endedRound(RoundEndReason.ALL_FINISHED, GO.plusSeconds(120));

        RoundResults results = RoundResults.of(allFinished, true, List.of(ANA, BEN), List.of(
                finished(ANA, GO.plusSeconds(120), 0),
                finished(BEN, GO.plusSeconds(30), 0)));

        assertEquals(List.of(
                won(BEN, 900, GO.plusSeconds(30), 1),
                won(ANA, 600, GO.plusSeconds(120), 2)), results.rows());
    }

    @Test
    void aRoundWhereEveryoneFinishedCannotHaveAnUnfinishedPlayer() {
        SessionRound allFinished = endedRound(RoundEndReason.ALL_FINISHED, GO.plusSeconds(120));

        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(allFinished, true, List.of(ANA, BEN),
                List.of(finished(ANA, GO.plusSeconds(120), 0))));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(allFinished, true, List.of(ANA),
                List.of(solving(ANA))));
    }

    @Test
    void attemptsOfPlayersWhoAreNotActiveAreLeftOut() {
        RoundResults results = RoundResults.of(TIME_UP, true, List.of(ANA), List.of(
                finished(BEN, GO, 0),
                solving(ANA)));

        assertEquals(List.of(closed(ANA, AttemptStatus.TIMEOUT, 1)), results.rows());
    }

    @Test
    void noActivePlayersGiveEmptyResults() {
        assertEquals(List.of(), RoundResults.of(TIME_UP, true, List.of(), List.of()).rows());
    }

    @Test
    void onlyAnEndedRoundHasResults() {
        SessionRound pending = lobbyGame(1).rounds().get(0);
        SessionRound running = lobbyGame(1).startRound(1, 1, WHISTLE).rounds().get(0);

        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(pending, true, List.of(ANA), List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(running, true, List.of(ANA), List.of()));
    }

    @Test
    void aFinishAfterTheRoundEndedIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(HOST, true, List.of(ANA),
                List.of(finished(ANA, GO.plusSeconds(101), 0))));
    }

    @Test
    void duplicatePlayersAndAttemptsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> RoundResults.of(TIME_UP, true, List.of(ANA, ANA), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> RoundResults.of(TIME_UP, true, List.of(ANA), List.of(solving(ANA), solving(ANA))));
    }

    @Test
    void missingValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(null, true, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(TIME_UP, true, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.of(TIME_UP, true, List.of(), null));
    }

    @Test
    void everyoneHasFinishedOnlyWhenEachActivePlayerHasAVerifiedFinish() {
        assertTrue(RoundResults.everyoneFinished(List.of(ANA, BEN), List.of(
                finished(BEN, GO.plusSeconds(30), 0),
                finished(ANA, GO.plusSeconds(60), 2))));
    }

    @Test
    void aPlayerStillSolvingOrWithoutAnAttemptKeepsTheRoundRunning() {
        assertFalse(RoundResults.everyoneFinished(List.of(ANA, BEN), List.of(
                finished(ANA, GO.plusSeconds(60), 0),
                solving(BEN))));
        assertFalse(RoundResults.everyoneFinished(List.of(ANA, BEN), List.of(
                finished(ANA, GO.plusSeconds(60), 0))));
    }

    @Test
    void finishesOfPlayersWhoAreNotActiveDoNotCount() {
        assertFalse(RoundResults.everyoneFinished(List.of(ANA), List.of(
                finished(BEN, GO.plusSeconds(60), 0))));
        assertTrue(RoundResults.everyoneFinished(List.of(ANA), List.of(
                finished(ANA, GO.plusSeconds(60), 0),
                solving(BEN))));
    }

    @Test
    void aRoundWithNoActivePlayersHasNotBeenFinishedByEveryone() {
        assertFalse(RoundResults.everyoneFinished(List.of(), List.of()));
    }

    @Test
    void everyoneFinishedRejectsMissingOrRepeatedValues() {
        assertThrows(IllegalArgumentException.class, () -> RoundResults.everyoneFinished(null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.everyoneFinished(List.of(ANA), null));
        assertThrows(IllegalArgumentException.class,
                () -> RoundResults.everyoneFinished(List.of(ANA, ANA), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> RoundResults.everyoneFinished(List.of(ANA), List.of(solving(ANA), solving(ANA))));
    }

    @Test
    void resultsListEachPlayerOnce() {
        PlayerRoundResult line = closed(ANA, AttemptStatus.TIMEOUT, 1);

        assertThrows(IllegalArgumentException.class, () -> new RoundResults(1, List.of(line, line)));
        assertThrows(IllegalArgumentException.class, () -> new RoundResults(0, List.of(line)));
        assertThrows(IllegalArgumentException.class, () -> new RoundResults(1, null));
    }

    /** LS-6d: the live board scores finishers now, as the round's end will, and shows the rest racing. */
    @Test
    void aRunningRoundScoresItsFinishersAndShowsTheRestRacing() {
        RoundResults board = RoundResults.running(RUNNING, true, FOUR_PLAYERS,
                List.of(solving(ANA, 2), finished(BEN, GO.plusSeconds(90), 1), finished(CAT, GO.plusSeconds(60), 0)));

        assertEquals(new RoundResults(1, List.of(
                won(CAT, 800, GO.plusSeconds(60), 1),
                won(BEN, 650, GO.plusSeconds(90), 1, 2),
                closed(ANA, AttemptStatus.SOLVING, 2, 3),
                closed(DAN, AttemptStatus.SOLVING, 3))), board);
    }

    @Test
    void onceEveryoneHasFinishedTheBoardMatchesTheEndedRoundsResults() {
        List<AttemptSummary> attempts = List.of(finished(ANA, GO.plusSeconds(30), 0),
                finished(BEN, GO.plusSeconds(90), 2));
        SessionRound ended = lobbyGame(1).startRound(1, 1, WHISTLE)
                .endRound(1, RoundEndReason.ALL_FINISHED, GO.plusSeconds(90)).rounds().get(0);

        assertEquals(RoundResults.of(ended, true, List.of(ANA, BEN), attempts),
                RoundResults.running(RUNNING, true, List.of(ANA, BEN), attempts));
    }

    @Test
    void onlyARunningRoundHasALiveBoard() {
        SessionRound pending = lobbyGame(1).rounds().get(0);

        assertThrows(IllegalArgumentException.class, () -> RoundResults.running(pending, true, FOUR_PLAYERS, List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.running(TIME_UP, true, FOUR_PLAYERS, List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.running(null, true, FOUR_PLAYERS, List.of()));
    }

    @Test
    void aRunningRoundHasNoClosedAttempts() {
        assertThrows(IllegalArgumentException.class, () -> RoundResults.running(RUNNING, true, FOUR_PLAYERS,
                List.of(unfinished(ANA, AttemptStatus.TIMEOUT))));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.running(RUNNING, true, List.of(ANA, ANA),
                List.of()));
        assertThrows(IllegalArgumentException.class, () -> RoundResults.running(RUNNING, true, null, List.of()));
    }

    private static AttemptSummary finished(long player, Instant at, int incorrectFinals) {
        return new AttemptSummary(player, AttemptStatus.VERIFIED_FINISHED, incorrectFinals, Optional.of(at));
    }

    private static AttemptSummary solving(long player) {
        return solving(player, 0);
    }

    private static AttemptSummary solving(long player, int incorrectFinals) {
        return new AttemptSummary(player, AttemptStatus.SOLVING, incorrectFinals, Optional.empty());
    }

    private static AttemptSummary unfinished(long player, AttemptStatus status) {
        return new AttemptSummary(player, status, 0, Optional.empty());
    }

    /** A verified finish with no wrong final answers. */
    private static PlayerRoundResult won(long player, int points, Instant at, int rank) {
        return won(player, points, at, 0, rank);
    }

    private static PlayerRoundResult won(long player, int points, Instant at, int incorrectFinals, int rank) {
        return new PlayerRoundResult(player, AttemptStatus.VERIFIED_FINISHED, points, Optional.of(at),
                incorrectFinals, rank);
    }

    /** An unfinished line with no wrong final answers. */
    private static PlayerRoundResult closed(long player, AttemptStatus status, int rank) {
        return closed(player, status, 0, rank);
    }

    private static PlayerRoundResult closed(long player, AttemptStatus status, int incorrectFinals, int rank) {
        return new PlayerRoundResult(player, status, 0, Optional.empty(), incorrectFinals, rank);
    }
}
