package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetRoundResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * LS-6c: when a round ends, everyone hears its results, and after the last
 * round the game's final results too; exactly what the host's results pages
 * show. Announcing never fails the end of the round.
 */
class RoundEndAnnouncerTest {
    private final ResultsGame race = new ResultsGame();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final RoundEndAnnouncer announcer = new RoundEndAnnouncer(race.endedRounds, race.participants, live);
    private final GetRoundResultsUseCase roundResults = new GetRoundResultsUseCase(race.endedRounds,
            race.participants, race.participants);
    private final GetGameResultsUseCase gameResults = new GetGameResultsUseCase(race.endedRounds,
            race.participants, race.participants);

    @Test
    void announcesTheRoundsResultsAsTheHostSeesThem() {
        race.play(1, RoundEndReason.HOST, 120);
        race.endedRounds.attempts(1, finished(race.ben, 30, 1), finished(race.ana, 90, 0));

        announcer.announce(race.game.id(), 1);

        assertEquals(List.of(new RecordingLiveUpdates.RoundEnded(roundResults.forHost(HOST, race.game.id(), 1))),
                live.announced());
    }

    @Test
    void afterTheLastRoundTheGamesFinalResultsFollow() {
        race.play(1, RoundEndReason.HOST, 120);
        race.play(2, RoundEndReason.TIME_UP, 600);
        race.endedRounds.attempts(2, finished(race.cam, 10, 0));

        announcer.announce(race.game.id(), 2);

        assertEquals(List.of(
                new RecordingLiveUpdates.RoundEnded(roundResults.forHost(HOST, race.game.id(), 2)),
                new RecordingLiveUpdates.GameFinished(gameResults.forHost(HOST, race.game.id()))),
                live.announced());
    }

    /** LS-7d: the game may close for its absent host before this announcement reads it; GAME_CLOSED says so. */
    @Test
    void aGameClosedForItsHostRightAfterTheRoundIsNotAnnouncedAsFinished() {
        race.play(1, RoundEndReason.TIME_UP, 300);
        race.sessions.store(race.current().closeForAbsentHost(LiveSessionUseCaseFixtures.NOW.plusSeconds(7 * 60)));

        announcer.announce(race.game.id(), 1);

        assertEquals(List.of(new RecordingLiveUpdates.RoundEnded(roundResults.forHost(HOST, race.game.id(), 1))),
                live.announced());
    }

    @Test
    void aGameThatCannotBeReadIsLoggedNotThrown() {
        announcer.announce(race.game.id() + 99, 1);

        assertEquals(List.of(), live.announced());
    }

    @Test
    void aRoundThatHasNotEndedIsNotAnnounced() {
        race.start(1);

        announcer.announce(race.game.id(), 1);

        assertEquals(List.of(), live.announced());
    }

    @Test
    void needsItsCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new RoundEndAnnouncer(null, race.participants, live));
        assertThrows(IllegalArgumentException.class, () -> new RoundEndAnnouncer(race.endedRounds, null, live));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundEndAnnouncer(race.endedRounds, race.participants, null));
    }
}
