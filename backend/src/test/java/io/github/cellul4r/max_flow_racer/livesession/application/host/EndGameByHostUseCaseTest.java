package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.GO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.RoundEndAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryRoundEndings;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.GameClosed;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.GameFinished;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.RoundEnded;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameClosing;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;

/**
 * LS-8d, FR-101: the host ends their game early. A running round ends with it
 * (owner, 2026-12-23), and everyone hears both ends, the round's first.
 */
class EndGameByHostUseCaseTest {
    private static final Instant END = GO.plusSeconds(60);

    private final ResultsGame race = new ResultsGame();
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(race.sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final RoundEndAnnouncer rounds = new RoundEndAnnouncer(race.endedRounds, race.participants, live);
    private final GameClosedAnnouncer closings = new GameClosedAnnouncer(race.endedRounds, race.participants, live);

    @Test
    void endingALobbyClosesItAtTheClockTimeAndFreesItsPin() {
        GameSession ended = endAt(END);

        assertEquals(SessionState.FINISHED, ended.state());
        assertEquals(Optional.of(new GameClosing(END, GameEndReason.ENDED_BY_HOST)), ended.closing());
        assertEquals(race.current(), ended);
        assertEquals(Optional.empty(), race.sessions.openByCode(ended.joinCode()));
        assertEquals(List.of(new GameClosed(results())), live.announced());
    }

    @Test
    void endingBetweenRoundsKeepsTheRoundsPlayed() {
        race.play(1, RoundEndReason.HOST, 30);
        GameSession between = race.current();

        GameSession ended = endAt(END);

        assertEquals(between.rounds(), ended.rounds());
        assertEquals(Optional.of(GameEndReason.ENDED_BY_HOST), ended.endReason());
        assertEquals(List.of(new GameClosed(results())), live.announced());
    }

    @Test
    void endingDuringARoundEndsTheRoundFirst() {
        race.start(1);

        GameSession ended = endAt(END);

        assertEquals(Optional.of(new RoundEnding(END, RoundEndReason.HOST)), ended.rounds().get(0).ending());
        assertEquals(Optional.of(GameEndReason.ENDED_BY_HOST), ended.endReason());
        assertEquals(2, live.announced().size());
        assertEquals(1, ((RoundEnded) live.announced().get(0)).results().round().roundNumber());
        assertEquals(new GameClosed(results()), live.announced().get(1));
    }

    /** Nothing is left unplayed, so the game is completed like any other. */
    @Test
    void endingDuringTheLastRoundCompletesTheGame() {
        race.play(1, RoundEndReason.HOST, 30);
        race.start(2);

        GameSession ended = endAt(END);

        assertEquals(Optional.of(GameEndReason.COMPLETED), ended.endReason());
        assertEquals(2, live.announced().size());
        assertEquals(2, ((RoundEnded) live.announced().get(0)).results().round().roundNumber());
        assertEquals(new GameFinished(results()), live.announced().get(1));
    }

    /** A double click, or a game the server closed a moment earlier: the host gets what they wanted. */
    @Test
    void endingAFinishedGameChangesAndAnnouncesNothing() {
        GameSession first = endAt(END);

        GameSession again = endAt(END.plusSeconds(5));

        assertEquals(first, again);
        assertEquals(first, race.current());
        assertEquals(1, live.announced().size());
    }

    @Test
    void anotherHostsOrAMissingGameIsNotFound() {
        long id = race.game.id();
        assertThrows(GameSessionNotFoundException.class, () -> useCaseAt(END).execute(OTHER_HOST, id));
        assertThrows(GameSessionNotFoundException.class, () -> useCaseAt(END).execute(HOST, id + 1));

        assertEquals(SessionState.LOBBY, race.current().state());
        assertEquals(List.of(), live.announced());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void rejectsInvalidIds(long invalid) {
        assertThrows(InvalidSessionRequestException.class, () -> useCaseAt(END).execute(invalid, race.game.id()));
        assertThrows(InvalidSessionRequestException.class, () -> useCaseAt(END).execute(HOST, invalid));
    }

    @Test
    void rejectsMissingDependencies() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalArgumentException.class, () -> new EndGameByHostUseCase(null, clock, rounds, closings));
        assertThrows(IllegalArgumentException.class, () -> new EndGameByHostUseCase(endings, null, rounds, closings));
        assertThrows(IllegalArgumentException.class, () -> new EndGameByHostUseCase(endings, clock, null, closings));
        assertThrows(IllegalArgumentException.class, () -> new EndGameByHostUseCase(endings, clock, rounds, null));
    }

    private GameSession endAt(Instant at) {
        return useCaseAt(at).execute(HOST, race.game.id());
    }

    private EndGameByHostUseCase useCaseAt(Instant at) {
        return new EndGameByHostUseCase(endings, Clock.fixed(at, ZoneOffset.UTC), rounds, closings);
    }

    private GameResultsView results() {
        return new GetGameResultsUseCase(race.endedRounds, race.participants, race.participants)
                .forHost(HOST, race.game.id());
    }
}
