package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.GameClosed;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/** LS-7d: a game closed for its absent host is announced with the standings so far (FR-108). */
class GameClosedAnnouncerTest {
    private final ResultsGame race = new ResultsGame();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final GameClosedAnnouncer announcer = new GameClosedAnnouncer(race.endedRounds, race.participants, live);
    private final GetGameResultsUseCase gameResults = new GetGameResultsUseCase(race.endedRounds,
            race.participants, race.participants);

    @Test
    void announcesTheStandingsSoFarAsTheHostSeesThem() {
        race.play(1, RoundEndReason.HOST, 120);
        race.endedRounds.attempts(1, finished(race.ben, 30, 1), finished(race.ana, 90, 0));
        close();

        announcer.announce(race.game.id());

        assertEquals(List.of(new GameClosed(gameResults.forHost(HOST, race.game.id()))), live.announced());
    }

    @Test
    void aGameClosedInItsLobbyHasNoRoundsAndEveryoneAtZero() {
        close();

        announcer.announce(race.game.id());

        GameClosed closed = (GameClosed) live.announced().getFirst();
        assertEquals(List.of(), closed.results().rounds());
        assertEquals(3, closed.results().players().size());
    }

    @Test
    void aGameThatCannotBeReadIsLoggedNotThrown() {
        announcer.announce(race.game.id() + 99);

        assertEquals(List.of(), live.announced());
    }

    @Test
    void needsItsCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new GameClosedAnnouncer(null, race.participants, live));
        assertThrows(IllegalArgumentException.class, () -> new GameClosedAnnouncer(race.endedRounds, null, live));
        assertThrows(IllegalArgumentException.class,
                () -> new GameClosedAnnouncer(race.endedRounds, race.participants, null));
    }

    private void close() {
        race.sessions.store(race.current().closeForAbsentHost(NOW.plusSeconds(7 * 60)));
    }
}
