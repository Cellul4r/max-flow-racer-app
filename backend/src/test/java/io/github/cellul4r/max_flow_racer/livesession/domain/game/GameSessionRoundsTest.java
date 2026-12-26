package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.lobbyGame;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.pendingRounds;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/**
 * The host starts rounds in order and ends them (FR-035, FR-043, FR-044,
 * FR-047, FR-048): LOBBY -> IN_ROUND <-> BETWEEN_ROUNDS -> FINISHED.
 */
class GameSessionRoundsTest {

    private static final int PLAYERS = 3;
    /** Round 1 of the fixture game runs 5 minutes after its 5-second countdown. */
    private static final Instant ROUND_ONE_GO = WHISTLE.plusSeconds(5);
    private static final Instant ROUND_ONE_STOP = ROUND_ONE_GO.plus(Duration.ofMinutes(5));

    @Test
    void startingTheFirstRoundCountsItDownAndPutsTheGameInRound() {
        GameSession game = lobbyGame(3).startRound(1, PLAYERS, WHISTLE);

        assertEquals(SessionState.IN_ROUND, game.state());
        assertEquals(pendingRounds(3).rounds().get(0).start(WHISTLE), game.rounds().get(0));
        assertEquals(RoundState.COUNTDOWN, game.rounds().get(0).state());
        assertEquals(Optional.of(new RoundTiming(WHISTLE, ROUND_ONE_GO, ROUND_ONE_STOP)),
                game.rounds().get(0).timing());
        assertEquals(pendingRounds(3).rounds().subList(1, 3), game.rounds().subList(1, 3));
        assertEquals(Optional.of(game.rounds().get(0)), game.runningRound());
    }

    @Test
    void startingKeepsEverythingElseAboutTheGame() {
        GameSession lobby = lobbyGame(2);
        GameSession game = lobby.startRound(1, PLAYERS, WHISTLE);

        assertEquals(lobby.id(), game.id());
        assertEquals(lobby.hostId(), game.hostId());
        assertEquals(lobby.sourceConfigurationId(), game.sourceConfigurationId());
        assertEquals(lobby.joinCode(), game.joinCode());
        assertEquals(lobby.settings(), game.settings());
        assertEquals(lobby.launchedAt(), game.launchedAt());
    }

    @Test
    void theNextRoundMayStartOnceTheGameIsBetweenRounds() {
        GameSession game = lobbyGame(3).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_GO);

        assertEquals(Optional.empty(), game.refusalToStart(2, PLAYERS));
        assertEquals(SessionState.IN_ROUND, game.startRound(2, PLAYERS, ROUND_ONE_GO.plusSeconds(60)).state());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedStarts")
    void refusesToStartARoundOutOfTurn(String situation, GameSession game, int roundNumber, int players,
            RoundControlRefusal refusal) {
        assertEquals(Optional.of(refusal), game.refusalToStart(roundNumber, players));
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> game.startRound(roundNumber, players, WHISTLE));
        assertEquals(refusal.message(), thrown.getMessage());
    }

    static Stream<Arguments> refusedStarts() {
        GameSession lobby = lobbyGame(3);
        GameSession inRoundOne = lobby.startRound(1, PLAYERS, WHISTLE);
        GameSession afterRoundOne = inRoundOne.endRound(1, RoundEndReason.HOST, ROUND_ONE_GO);
        GameSession finished = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_GO);
        return Stream.of(
                arguments("round 0", lobby, 0, PLAYERS, RoundControlRefusal.NO_SUCH_ROUND),
                arguments("round 4 of 3", lobby, 4, PLAYERS, RoundControlRefusal.NO_SUCH_ROUND),
                arguments("finished game", finished, 1, PLAYERS, RoundControlRefusal.GAME_FINISHED),
                arguments("finished game without players", finished, 1, 0, RoundControlRefusal.GAME_FINISHED),
                arguments("round 1 still running", inRoundOne, 2, PLAYERS, RoundControlRefusal.ROUND_RUNNING),
                arguments("round 1 twice at once", inRoundOne, 1, PLAYERS, RoundControlRefusal.ROUND_RUNNING),
                arguments("round 2 before round 1", lobby, 2, PLAYERS, RoundControlRefusal.NOT_NEXT_ROUND),
                arguments("round 1 again", afterRoundOne, 1, PLAYERS, RoundControlRefusal.NOT_NEXT_ROUND),
                arguments("round 3 before round 2", afterRoundOne, 3, PLAYERS, RoundControlRefusal.NOT_NEXT_ROUND),
                arguments("no players", lobby, 1, 0, RoundControlRefusal.NO_PLAYERS),
                arguments("no players left after a round", afterRoundOne, 2, 0, RoundControlRefusal.NO_PLAYERS));
    }

    @Test
    void rejectsANegativePlayerCountOrAMissingTime() {
        assertThrows(IllegalArgumentException.class, () -> lobbyGame(1).refusalToStart(1, -1));
        assertThrows(IllegalArgumentException.class, () -> lobbyGame(1).startRound(1, PLAYERS, null));
    }

    @Test
    void endingARoundThatIsNotTheLastPutsTheGameBetweenRounds() {
        GameSession game = lobbyGame(3).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_GO.plusSeconds(30));

        assertEquals(SessionState.BETWEEN_ROUNDS, game.state());
        assertEquals(Optional.of(new RoundEnding(ROUND_ONE_GO.plusSeconds(30), RoundEndReason.HOST)),
                game.rounds().get(0).ending());
        assertEquals(Optional.empty(), game.runningRound());
    }

    @Test
    void endingTheLastRoundFinishesTheGame() {
        GameSession game = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.ALL_FINISHED, ROUND_ONE_GO.plusSeconds(90));

        assertEquals(SessionState.FINISHED, game.state());
        assertEquals(RoundState.ENDED, game.rounds().get(0).state());
    }

    @ParameterizedTest
    @EnumSource(RoundEndReason.class)
    void anEndFromTheDeadlineOnIsTimeUp(RoundEndReason reason) {
        GameSession game = lobbyGame(2).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, reason, ROUND_ONE_STOP.plusSeconds(3));

        assertEquals(Optional.of(new RoundEnding(ROUND_ONE_STOP, RoundEndReason.TIME_UP)),
                game.rounds().get(0).ending());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedEnds")
    void refusesToEndARoundThatIsNotRunning(String situation, GameSession game, int roundNumber,
            RoundControlRefusal refusal) {
        assertEquals(Optional.of(refusal), game.refusalToEnd(roundNumber));
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> game.endRound(roundNumber, RoundEndReason.HOST, ROUND_ONE_GO));
        assertEquals(refusal.message(), thrown.getMessage());
    }

    static Stream<Arguments> refusedEnds() {
        GameSession lobby = lobbyGame(3);
        GameSession afterRoundOne = lobby.startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_GO);
        GameSession inRoundTwo = afterRoundOne.startRound(2, PLAYERS, ROUND_ONE_GO.plusSeconds(60));
        return Stream.of(
                arguments("round 0", lobby, 0, RoundControlRefusal.NO_SUCH_ROUND),
                arguments("round 4 of 3", inRoundTwo, 4, RoundControlRefusal.NO_SUCH_ROUND),
                arguments("round 1 in the lobby", lobby, 1, RoundControlRefusal.ROUND_NOT_STARTED),
                arguments("round 3 during round 2", inRoundTwo, 3, RoundControlRefusal.ROUND_NOT_STARTED),
                arguments("round 1 twice", afterRoundOne, 1, RoundControlRefusal.ROUND_ALREADY_ENDED),
                arguments("round 1 during round 2", inRoundTwo, 1, RoundControlRefusal.ROUND_ALREADY_ENDED));
    }

    @Test
    void skippingTheCountdownStartsTheRunningRoundNow() {
        GameSession countingDown = lobbyGame(3).startRound(1, PLAYERS, WHISTLE);
        Instant now = WHISTLE.plusSeconds(2);

        GameSession game = countingDown.skipCountdown(1, now);

        assertEquals(Optional.empty(), countingDown.refusalToSkipCountdown(1));
        assertEquals(SessionState.IN_ROUND, game.state());
        assertEquals(countingDown.rounds().get(0).skipCountdown(now), game.rounds().get(0));
        assertEquals(countingDown.rounds().subList(1, 3), game.rounds().subList(1, 3));
    }

    /** The same rounds that can't be ended: only a running round has a countdown. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedEnds")
    void refusesToSkipTheCountdownOfARoundThatIsNotRunning(String situation, GameSession game, int roundNumber,
            RoundControlRefusal refusal) {
        assertEquals(Optional.of(refusal), game.refusalToSkipCountdown(roundNumber));
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> game.skipCountdown(roundNumber, ROUND_ONE_GO));
        assertEquals(refusal.message(), thrown.getMessage());
    }

    @Test
    void endingRunsTheRoundsChecksOnTheRunningRound() {
        GameSession running = lobbyGame(1).startRound(1, PLAYERS, WHISTLE);

        assertEquals(Optional.empty(), running.refusalToEnd(1));
        assertThrows(IllegalArgumentException.class, () -> running.endRound(1, null, ROUND_ONE_GO));
        assertThrows(IllegalArgumentException.class, () -> running.endRound(1, RoundEndReason.HOST, null));
    }

    @Test
    void aWholeGameRunsItsRoundsInOrderUntilItFinishes() {
        Instant roundTwoWhistle = ROUND_ONE_GO.plusSeconds(120);
        Instant roundTwoStop = roundTwoWhistle.plusSeconds(5).plus(Duration.ofMinutes(10));
        Instant roundThreeWhistle = roundTwoStop.plusSeconds(60);
        Instant roundThreeFinish = roundThreeWhistle.plusSeconds(5 + 200);

        GameSession game = lobbyGame(3)
                .startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_GO.plusSeconds(60))
                .startRound(2, PLAYERS, roundTwoWhistle)
                .endRound(2, RoundEndReason.TIME_UP, roundTwoStop)
                .startRound(3, PLAYERS, roundThreeWhistle);
        assertEquals(SessionState.IN_ROUND, game.state());

        GameSession finished = game.endRound(3, RoundEndReason.ALL_FINISHED, roundThreeFinish);

        assertEquals(SessionState.FINISHED, finished.state());
        assertEquals(List.of(
                new RoundEnding(ROUND_ONE_GO.plusSeconds(60), RoundEndReason.HOST),
                new RoundEnding(roundTwoStop, RoundEndReason.TIME_UP),
                new RoundEnding(roundThreeFinish, RoundEndReason.ALL_FINISHED)),
                finished.rounds().stream().map(round -> round.ending().orElseThrow()).toList());
        assertEquals(Optional.of(RoundControlRefusal.GAME_FINISHED), finished.refusalToStart(1, PLAYERS));
    }

    @Test
    void aGameHasNoEndTimeUntilItsLastRoundEnds() {
        GameSession inRoundOne = lobbyGame(2).startRound(1, PLAYERS, WHISTLE);
        GameSession betweenRounds = inRoundOne.endRound(1, RoundEndReason.HOST, ROUND_ONE_GO);

        assertEquals(Optional.empty(), lobbyGame(2).endedAt());
        assertEquals(Optional.empty(), inRoundOne.endedAt());
        assertEquals(Optional.empty(), betweenRounds.endedAt());
    }

    @Test
    void aFinishedGameEndedWhenItsLastRoundEnded() {
        GameSession finishedLate = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_STOP.plusSeconds(3));

        assertEquals(Optional.of(ROUND_ONE_STOP), finishedLate.endedAt(), "an end after the deadline is time up");
    }

    @ParameterizedTest
    @EnumSource(RoundControlRefusal.class)
    void everyRefusalHasASentenceForTheHost(RoundControlRefusal refusal) {
        assertFalse(refusal.message().isBlank());
    }
}
